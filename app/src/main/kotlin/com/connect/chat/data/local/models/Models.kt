package com.connect.chat.data.local.models

import kotlinx.serialization.Serializable

@Serializable
enum class MessageType {
    TEXT,
    AUDIO,
    IMAGE,
    VIDEO,
    FILE,
    CALL_LOG,
    SYSTEM,
    ANNOUNCEMENT
}

@Serializable
enum class MessageStatus {
    SENDING,
    SENT,
    DELIVERED,
    READ
}

@Serializable
enum class CallType {
    AUDIO,
    VIDEO
}

@Serializable
enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED
}

@Serializable
enum class StatusMediaType {
    TEXT,
    IMAGE,
    VIDEO
}

@Serializable
enum class VaultCategory(val label: String) {
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    DOCUMENTS("Documents"),
    AUDIO("Audio"),
    PROTECTED("Protected")
}

@Serializable
data class VaultFileItem(
    val id: String,
    val originalName: String,
    val mimeType: String,
    val category: VaultCategory,
    val encryptedPath: String,
    val sizeBytes: Long,
    val encryptedSizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val keyAlias: String = "zerotrace_vault_master_key"
)

@Serializable
data class StatusItem(
    val id: String,
    val ownerId: String,
    val ownerName: String,
    val ownerHandle: String = "",
    val ownerAvatarSeed: String = ownerId,
    val mediaType: StatusMediaType = StatusMediaType.TEXT,
    val textContent: String = "",
    val caption: String = "",
    val backgroundColorHex: String = "#00897B",
    val mediaLocalPath: String? = null,
    val mediaMimeType: String? = null,
    val mediaSizeBytes: Long? = null,
    val mediaDurationSeconds: Int? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val expiresAt: Long = timestamp + 24L * 60L * 60L * 1000L,
    val isViewed: Boolean = false
)

@Serializable
enum class DiscoverabilityVisibility(val label: String, val summary: String) {
    EVERYONE(
        label = "Everyone",
        summary = "Anyone on ZeroTrace can find you using only the search methods you enable below."
    ),
    CONTACTS(
        label = "My Contacts",
        summary = "Only approved contacts can discover you through the search methods you enable below."
    ),
    NOBODY(
        label = "Nobody",
        summary = "Hide your account from all search and contact discovery. Existing conversations continue working."
    )
}

@Serializable
enum class ProfilePhotoVisibility(val label: String, val summary: String) {
    EVERYONE(
        label = "Everyone",
        summary = "Anyone on ZeroTrace can see your profile photo (blocked contacts are always excluded)."
    ),
    CONTACTS(
        label = "My Contacts",
        summary = "Only approved contacts in your ZeroTrace list can see your profile photo."
    ),
    NOBODY(
        label = "Nobody",
        summary = "Your profile photo stays strictly on this device and is never shared."
    )
}

@Serializable
enum class DiscoverySearchChannel {
    AUTO,
    USERNAME,
    EMAIL,
    PHONE,
    CONTACT_DISCOVERY
}

@Serializable
data class DiscoverabilitySettings(
    val visibility: DiscoverabilityVisibility = DiscoverabilityVisibility.NOBODY,
    val searchableByUsername: Boolean = true,
    val searchableByEmail: Boolean = false,
    val searchableByPhone: Boolean = false,
    val contactDiscoveryEnabled: Boolean = false
) {
    fun allowsChannel(channel: DiscoverySearchChannel): Boolean {
        if (visibility == DiscoverabilityVisibility.NOBODY) return false
        return when (channel) {
            DiscoverySearchChannel.USERNAME -> searchableByUsername
            DiscoverySearchChannel.EMAIL -> searchableByEmail
            DiscoverySearchChannel.PHONE -> searchableByPhone
            DiscoverySearchChannel.CONTACT_DISCOVERY -> contactDiscoveryEnabled
            DiscoverySearchChannel.AUTO ->
                searchableByUsername || searchableByEmail || searchableByPhone
        }
    }
}

@Serializable
data class User(
    val id: String,
    val name: String,
    val phoneOrHandle: String,
    val email: String? = null,
    val phoneNumber: String? = null,
    val statusMessage: String = "Hey there! I am using ZeroTrace (Device-Only Storage).",
    val avatarSeed: String = "me",
    val isOnline: Boolean = true,
    val discoverability: DiscoverabilitySettings = DiscoverabilitySettings()
)

@Serializable
data class Contact(
    val id: String,
    val name: String,
    val phoneOrHandle: String,
    val email: String = "",
    val phoneNumber: String = "",
    val statusMessage: String = "Available",
    val avatarSeed: String = "",
    val lastSeen: Long = System.currentTimeMillis(),
    val isOnline: Boolean = false,
    val isSaved: Boolean = true,
    val isBlocked: Boolean = false,
    val isFavorite: Boolean = false
)

@Serializable
data class Conversation(
    val id: String,
    val contactId: String,
    val contactName: String,
    val contactPhoneOrHandle: String,
    val contactAvatarSeed: String,
    val lastMessage: String,
    val lastMessageTimestamp: Long,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isLocked: Boolean = false,
    val isMuted: Boolean = false,
    val isOnline: Boolean = false,
    val lastMessageStatus: MessageStatus = MessageStatus.READ,
    val isGroup: Boolean = false,
    val groupId: String? = null,
    val myGroupRole: String? = null,
    val memberCount: Int = 0,
    val botsEnabled: Boolean = true,
    val groupCategory: String = "GENERAL",
    val groupDescription: String = "",
    val notificationPref: String = "ALL",
    val pinnedMessageId: String? = null
)

@Serializable
data class Message(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val receiverId: String,
    val content: String,
    val type: MessageType = MessageType.TEXT,
    val status: MessageStatus = MessageStatus.SENT,
    val timestamp: Long = System.currentTimeMillis(),
    val mediaDurationSeconds: Int? = null,
    val mediaLocalPath: String? = null,
    val mediaFileName: String? = null,
    val mediaMimeType: String? = null,
    val mediaSizeBytes: Long? = null,
    val isDeviceOnly: Boolean = true,
    val replyToMessageId: String? = null,
    val replySenderName: String? = null,
    val replyPreview: String? = null,
    val replyType: MessageType? = null,
    val editedAt: Long? = null,
    val isForwarded: Boolean = false,
    val forwardedFromName: String? = null,
    val isPinned: Boolean = false,
    val pinnedAt: Long? = null,
    val senderType: String = "HUMAN",
    val botId: String? = null,
    val botOwnerAdminId: String? = null,
    val senderDisplayName: String? = null,
    val isAnnouncement: Boolean = false,
    val acknowledgedByCount: Int = 0,
    val hasAcknowledged: Boolean = false,
    val groupId: String? = null
)

@Serializable
data class MessageReaction(
    val messageId: String,
    val conversationId: String,
    val reactorId: String,
    val reactorName: String = "",
    val emoji: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
data class CallRecord(
    val id: String,
    val contactId: String,
    val contactName: String,
    val contactAvatarSeed: String,
    val callType: CallType,
    val direction: CallDirection,
    val timestamp: Long = System.currentTimeMillis(),
    val durationSeconds: Int = 0,
    val isGroup: Boolean = false,
    val groupId: String? = null,
    val participantCount: Int = 1,
    val callStatus: String = ""
)

data class StorageStats(
    val totalMessagesOnDevice: Int,
    val totalConversations: Int,
    val totalCallRecords: Int,
    val databaseSizeBytes: Long,
    val cloudRetentionBytes: Long = 0L, // Zero message cloud retention
    val vaultEncryptedFilesCount: Int = 0,
    val vaultEncryptedBytes: Long = 0L,
    val chatMediaBytes: Long = 0L
)
