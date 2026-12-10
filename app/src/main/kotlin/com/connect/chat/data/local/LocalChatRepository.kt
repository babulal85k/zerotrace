package com.connect.chat.data.local

import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.GroupBotMember
import com.connect.chat.data.local.models.GroupDetailsPayload
import com.connect.chat.data.local.models.GroupInfo
import com.connect.chat.data.local.models.GroupMember
import com.connect.chat.data.local.models.GroupNotificationPref
import com.connect.chat.data.local.models.GroupPinnedMessage
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteRedemptionEvent
import com.connect.chat.data.local.models.InviteStatus
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageReaction
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.data.local.models.User
import com.connect.chat.data.local.models.VaultFileItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.util.UUID

data class ReactionMutationResult(
    val applied: MessageReaction?,
    val previous: MessageReaction?,
    val wasRemoved: Boolean
)

interface ChatRepository {
    fun getConversationsFlow(): Flow<List<Conversation>>
    fun getMessagesFlow(conversationId: String): Flow<List<Message>>
    fun getReactionsFlow(conversationId: String): Flow<Map<String, List<MessageReaction>>>
    fun getCallRecordsFlow(): Flow<List<CallRecord>>
    fun getContactsFlow(): Flow<List<Contact>>
    fun getStatusesFlow(): Flow<List<StatusItem>>
    fun getStorageStatsFlow(): Flow<StorageStats>

    suspend fun getCurrentUser(): User
    suspend fun updateUser(user: User)
    suspend fun syncSignedInUser(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String = "",
        phoneNumber: String = "",
        statusMessage: String = "🔒 Storing chats strictly on this device",
        avatarSeed: String = uid,
        discoverability: DiscoverabilitySettings = DiscoverabilitySettings()
    ): User
    suspend fun updateDiscoverability(settings: DiscoverabilitySettings)
    suspend fun getBlockedContactIds(): Set<String>
    suspend fun getContact(contactId: String): Contact?
    suspend fun saveContact(contact: Contact)
    suspend fun markContactSaved(contactId: String)
    suspend fun deleteContact(contactId: String)
    suspend fun addContact(
        name: String,
        phoneOrHandle: String,
        customUid: String? = null,
        email: String = "",
        phoneNumber: String = "",
        isSaved: Boolean = true
    ): Contact

    suspend fun sendMessage(
        conversationId: String,
        recipientId: String,
        content: String,
        type: MessageType = MessageType.TEXT,
        mediaDurationSeconds: Int? = null,
        mediaLocalPath: String? = null,
        mediaFileName: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Long? = null,
        replyToMessageId: String? = null,
        replySenderName: String? = null,
        replyPreview: String? = null,
        replyType: MessageType? = null,
        isForwarded: Boolean = false,
        forwardedFromName: String? = null
    ): Message
    suspend fun receiveIncomingMessage(message: Message, senderName: String? = null, senderHandle: String? = null)
    suspend fun updateMessagesStatus(messageIds: List<String>, status: MessageStatus)
    suspend fun markIncomingMessagesReadAndGetIds(conversationId: String, senderId: String): List<String>
    suspend fun deleteMessageForMe(messageId: String, conversationId: String)
    suspend fun deleteMessageByRemoteRevoke(targetMessageId: String, senderId: String)
    suspend fun ensureIncomingCallerContact(callerId: String, callerName: String, callerHandle: String, markSaved: Boolean)
    suspend fun markConversationRead(conversationId: String)
    suspend fun setConversationArchived(conversationId: String, archived: Boolean)
    suspend fun setConversationLocked(conversationId: String, locked: Boolean)
    suspend fun setConversationPinned(conversationId: String, pinned: Boolean)
    suspend fun setConversationMuted(conversationId: String, muted: Boolean)
    suspend fun setContactBlocked(contactId: String, blocked: Boolean)
    suspend fun deleteConversation(conversationId: String)
    suspend fun startOrGetConversation(contact: Contact): String

    suspend fun recordCall(
        contactId: String,
        contactName: String,
        contactAvatarSeed: String,
        callType: CallType,
        direction: CallDirection,
        durationSeconds: Int
    )
    suspend fun recordGroupCall(
        callId: String,
        groupId: String,
        groupName: String,
        callType: CallType,
        direction: CallDirection,
        durationSeconds: Int,
        participantCount: Int,
        callStatus: String = "ENDED"
    )
    suspend fun deleteCallRecord(callId: String)
    suspend fun deleteCallRecords(callIds: Collection<String>)
    suspend fun clearAllCallRecords()

    suspend fun toggleOrSetOwnReaction(
        messageId: String,
        conversationId: String,
        emoji: String
    ): ReactionMutationResult

    suspend fun saveLocalGroupMessage(groupId: String, message: Message)
    suspend fun receiveIncomingGroupMessage(
        message: Message,
        groupId: String,
        groupName: String? = null
    )

    suspend fun getSavedContacts(): List<Contact>
    suspend fun createMyStatus(
        mediaType: StatusMediaType,
        textContent: String = "",
        caption: String = "",
        backgroundColorHex: String = "#00897B",
        mediaLocalPath: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Long? = null,
        mediaDurationSeconds: Int? = null
    ): StatusItem
    suspend fun receiveIncomingStatus(status: StatusItem, senderName: String?, senderHandle: String?): Boolean
    suspend fun markStatusViewed(statusId: String)
    suspend fun deleteMyStatus(statusId: String)
    suspend fun deleteRemoteStatus(statusId: String, ownerId: String)

    suspend fun clearDeviceData()
    suspend fun clearAccountData()
    suspend fun seedSampleData()
}

class LocalChatRepository(
    private val database: ConnectDatabase
) : ChatRepository {

    override fun getConversationsFlow(): Flow<List<Conversation>> = flow {
        emit(database.getAllConversations())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllConversations())
        }
    }.distinctUntilChanged()

    override fun getMessagesFlow(conversationId: String): Flow<List<Message>> = flow {
        emit(database.getMessagesForConversation(conversationId))
        database.dbChangeTrigger.conflate().collect {
            emit(database.getMessagesForConversation(conversationId))
        }
    }.distinctUntilChanged()

    fun getRecentMessagesFlow(conversationId: String, limit: Int): Flow<List<Message>> = flow {
        emit(database.getRecentMessagesForConversation(conversationId, limit))
        database.dbChangeTrigger.conflate().collect {
            emit(database.getRecentMessagesForConversation(conversationId, limit))
        }
    }.distinctUntilChanged()

    suspend fun getMessageCount(conversationId: String): Int =
        database.getMessageCount(conversationId)

    suspend fun getMessageById(messageId: String): Message? =
        database.getMessageById(messageId)

    override fun getReactionsFlow(conversationId: String): Flow<Map<String, List<MessageReaction>>> = flow {
        emit(database.getReactionsForConversation(conversationId))
        database.dbChangeTrigger.conflate().collect {
            emit(database.getReactionsForConversation(conversationId))
        }
    }.distinctUntilChanged()

    override fun getCallRecordsFlow(): Flow<List<CallRecord>> = flow {
        emit(database.getAllCallRecords())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllCallRecords())
        }
    }.distinctUntilChanged()

    override fun getContactsFlow(): Flow<List<Contact>> = flow {
        emit(database.getAllContacts())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllContacts())
        }
    }.distinctUntilChanged()

    override fun getStatusesFlow(): Flow<List<StatusItem>> = flow {
        suspend fun loadSavedOnlyStatuses(): List<StatusItem> {
            val me = database.getCurrentUser()
            val savedContacts = database.getAllContacts().filter { it.isSaved }.associateBy { it.id }
            return database.getActiveStatuses().mapNotNull { item ->
                when {
                    item.ownerId == me.id -> item.copy(
                        ownerName = me.name,
                        ownerAvatarSeed = me.avatarSeed
                    )
                    savedContacts.containsKey(item.ownerId) -> {
                        val c = savedContacts.getValue(item.ownerId)
                        item.copy(
                            ownerName = c.name.ifBlank { item.ownerName },
                            ownerAvatarSeed = c.avatarSeed.ifBlank { item.ownerId }
                        )
                    }
                    else -> null // Strictly hide statuses from non-saved contacts!
                }
            }
        }

        emit(loadSavedOnlyStatuses())
        database.dbChangeTrigger.conflate().collect {
            emit(loadSavedOnlyStatuses())
        }
    }.distinctUntilChanged()

    override fun getStorageStatsFlow(): Flow<StorageStats> = flow {
        emit(database.getStorageStats())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getStorageStats())
        }
    }.distinctUntilChanged()

    fun getVaultFilesFlow(): Flow<List<VaultFileItem>> = flow {
        emit(database.getAllVaultFiles())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllVaultFiles())
        }
    }.distinctUntilChanged()

    fun getAllMediaMessagesFlow(): Flow<List<Message>> = flow {
        emit(database.getAllMediaMessages())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllMediaMessages())
        }
    }.distinctUntilChanged()

    fun getBlockedContactsFlow(): Flow<List<Contact>> = flow {
        emit(database.getBlockedContacts())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getBlockedContacts())
        }
    }.distinctUntilChanged()

    suspend fun saveVaultFile(item: VaultFileItem) = database.saveVaultFile(item)

    suspend fun deleteVaultFile(item: VaultFileItem) = database.deleteVaultFile(item)

    suspend fun searchMessages(query: String): List<Pair<Message, Conversation>> =
        database.searchMessages(query)

    suspend fun pruneExpiredMessages(conversationId: String, maxAgeMillis: Long): Int =
        database.pruneExpiredMessages(conversationId, maxAgeMillis)

    suspend fun getConversation(conversationId: String): Conversation? =
        database.getConversationById(conversationId)

    override suspend fun getCurrentUser(): User = database.getCurrentUser()

    override suspend fun updateUser(user: User) {
        database.saveUser(user)
    }

    override suspend fun syncSignedInUser(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String,
        phoneNumber: String,
        statusMessage: String,
        avatarSeed: String,
        discoverability: DiscoverabilitySettings
    ): User {
        val safeHandle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = phoneOrHandle,
            email = email,
            phoneNumber = phoneNumber,
            internalUid = uid
        )
        val user = User(
            id = uid,
            name = PublicIdentityUtils.resolvePublicDisplayName(name, internalUid = uid),
            phoneOrHandle = safeHandle,
            email = email.takeIf { it.isNotBlank() },
            phoneNumber = phoneNumber.takeIf { it.isNotBlank() },
            statusMessage = statusMessage.ifBlank { "🔒 Storing chats strictly on this device" },
            avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(uid, avatarSeed),
            isOnline = true,
            discoverability = discoverability
        )
        database.replaceCurrentUser(user)
        return user
    }

    override suspend fun updateDiscoverability(settings: DiscoverabilitySettings) {
        val current = database.getCurrentUser()
        database.saveUser(current.copy(discoverability = settings))
    }

    override suspend fun getBlockedContactIds(): Set<String> =
        database.getBlockedContacts().map { it.id }.toSet()

    override suspend fun getContact(contactId: String): Contact? = database.getContact(contactId)

    private fun mergeContactPreservingDetails(existing: Contact?, incoming: Contact): Contact {
        if (existing == null) return incoming
        val incomingHandle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = incoming.phoneOrHandle,
            email = incoming.email,
            phoneNumber = incoming.phoneNumber,
            internalUid = incoming.id
        )
        val existingHandle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = existing.phoneOrHandle,
            email = existing.email,
            phoneNumber = existing.phoneNumber,
            internalUid = existing.id
        )
        val resolvedHandle = when {
            existingHandle.isBlank() -> incomingHandle
            incomingHandle.isNotBlank() && incomingHandle != "Connected via Invite" -> incomingHandle
            else -> existingHandle
        }

        val incomingStatus = incoming.statusMessage.trim()
        val existingStatus = existing.statusMessage.trim()
        val isPlaceholderStatus = { s: String ->
            s.isBlank() ||
                s.startsWith("Matched by ") ||
                s == "Matched via contacts" ||
                s == "Discoverable user" ||
                s == "Save ID to chat & call" ||
                s == "Save contact to chat & call" ||
                s == "ZeroTrace User • Device-Only" ||
                s == "Available"
        }
        val resolvedStatus = when {
            !isPlaceholderStatus(existingStatus) -> existingStatus
            incomingStatus.isNotBlank() -> incomingStatus
            else -> existingStatus
        }

        return existing.copy(
            name = PublicIdentityUtils.resolvePublicDisplayName(
                incoming.name,
                fallback = PublicIdentityUtils.resolvePublicDisplayName(existing.name, internalUid = existing.id),
                internalUid = incoming.id
            ),
            phoneOrHandle = resolvedHandle,
            email = existing.email.ifBlank { incoming.email },
            phoneNumber = existing.phoneNumber.ifBlank { incoming.phoneNumber },
            statusMessage = resolvedStatus,
            avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(
                existing.id,
                incoming.avatarSeed.ifBlank { existing.avatarSeed }
            ),
            lastSeen = maxOf(existing.lastSeen, incoming.lastSeen),
            isOnline = existing.isOnline || incoming.isOnline,
            isSaved = existing.isSaved || incoming.isSaved,
            isBlocked = existing.isBlocked || incoming.isBlocked,
            isFavorite = existing.isFavorite || incoming.isFavorite
        )
    }

    suspend fun setContactFavorite(contactId: String, favorite: Boolean) {
        database.setContactFavorite(contactId, favorite)
    }

    override suspend fun saveContact(contact: Contact) {
        val merged = mergeContactPreservingDetails(database.getContact(contact.id), contact)
        database.saveContact(merged)
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.firebaseRelay.syncContactRelationship(
                peerId = merged.id,
                approved = merged.isSaved && !merged.isBlocked,
                contact = merged
            )
            if (merged.isBlocked) {
                com.connect.chat.ConnectApp.instance.firebaseRelay.syncContactBlock(merged.id, true)
            }
        }
    }

    override suspend fun markContactSaved(contactId: String) {
        database.markContactSaved(contactId)
        val contact = database.getContact(contactId)
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.firebaseRelay.syncContactRelationship(
                peerId = contactId,
                approved = contact?.isBlocked != true,
                contact = contact
            )
        }
    }

    override suspend fun deleteContact(contactId: String) {
        database.deleteContact(contactId)
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.firebaseRelay.syncContactRelationship(contactId, false)
            com.connect.chat.ConnectApp.instance.firebaseRelay.syncContactBlock(contactId, false)
        }
    }

    override suspend fun addContact(
        name: String,
        phoneOrHandle: String,
        customUid: String?,
        email: String,
        phoneNumber: String,
        isSaved: Boolean
    ): Contact {
        val contactId = customUid?.takeIf { it.isNotBlank() }
            ?: ("c_" + UUID.randomUUID().toString().substring(0, 8))
        val resolvedEmail = email.ifBlank { if (phoneOrHandle.contains("@")) phoneOrHandle.trim().lowercase() else "" }
        val resolvedPhone = phoneNumber.ifBlank { if (!phoneOrHandle.contains("@")) phoneOrHandle.trim() else "" }
        val contact = Contact(
            id = contactId,
            name = name,
            phoneOrHandle = phoneOrHandle.ifBlank { resolvedEmail.ifBlank { resolvedPhone } },
            email = resolvedEmail,
            phoneNumber = resolvedPhone,
            statusMessage = "ZeroTrace User • Device-Only",
            avatarSeed = contactId,
            lastSeen = System.currentTimeMillis(),
            isOnline = true,
            isSaved = isSaved
        )
        database.saveContact(contact)
        return contact
    }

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
    ): Message {
        val currentUser = database.getCurrentUser()
        val message = Message(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            senderId = currentUser.id,
            receiverId = recipientId,
            content = content,
            type = type,
            status = MessageStatus.SENDING,
            timestamp = System.currentTimeMillis(),
            mediaDurationSeconds = mediaDurationSeconds,
            mediaLocalPath = mediaLocalPath,
            mediaFileName = mediaFileName,
            mediaMimeType = mediaMimeType,
            mediaSizeBytes = mediaSizeBytes,
            isDeviceOnly = true,
            replyToMessageId = replyToMessageId,
            replySenderName = replySenderName,
            replyPreview = replyPreview,
            replyType = replyType,
            isForwarded = isForwarded,
            forwardedFromName = forwardedFromName
        )
        database.saveMessage(message)
        return message
    }

    typealias ReactionMutationResult = com.connect.chat.data.local.ReactionMutationResult

    suspend fun editOwnMessage(messageId: String, newContent: String): Message? {
        val trimmed = newContent.trim()
        if (trimmed.isBlank()) return null
        val currentUser = database.getCurrentUser()
        return database.editMessageContent(
            messageId = messageId,
            expectedSenderId = currentUser.id,
            newContent = trimmed,
            editedAt = System.currentTimeMillis()
        )
    }

    suspend fun applyRemoteMessageEdit(
        messageId: String,
        senderId: String,
        newContent: String,
        editedAt: Long
    ): Boolean {
        val clean = newContent.trim()
        if (clean.isBlank()) return false
        return database.editMessageContent(
            messageId = messageId,
            expectedSenderId = senderId,
            newContent = clean,
            editedAt = editedAt
        ) != null
    }

    suspend fun setMessagePinned(
        messageId: String,
        conversationId: String,
        pinned: Boolean
    ): Boolean {
        return database.setMessagePinned(
            messageId = messageId,
            conversationId = conversationId,
            pinned = pinned,
            pinnedAt = if (pinned) System.currentTimeMillis() else null
        )
    }

    override suspend fun toggleOrSetOwnReaction(
        messageId: String,
        conversationId: String,
        emoji: String
    ): ReactionMutationResult {
        val currentUser = database.getCurrentUser()
        val targetMsg = database.getMessageById(messageId)
        val resolvedConvId = targetMsg?.conversationId ?: conversationId
        val previous = database.getReaction(messageId, currentUser.id)
        return if (previous != null && previous.emoji == emoji) {
            database.removeReaction(messageId, currentUser.id)
            ReactionMutationResult(applied = null, previous = previous, wasRemoved = true)
        } else {
            val next = MessageReaction(
                messageId = messageId,
                conversationId = resolvedConvId,
                reactorId = currentUser.id,
                reactorName = currentUser.name,
                emoji = emoji,
                timestamp = System.currentTimeMillis()
            )
            database.upsertReaction(next)
            ReactionMutationResult(applied = next, previous = previous, wasRemoved = false)
        }
    }

    suspend fun rollbackReactionMutation(
        messageId: String,
        reactorId: String,
        previous: MessageReaction?
    ) {
        if (previous != null) {
            database.upsertReaction(previous)
        } else {
            database.removeReaction(messageId, reactorId)
        }
    }

    suspend fun applyRemoteReaction(
        messageId: String,
        fallbackConversationId: String,
        reactorId: String,
        reactorName: String,
        emoji: String?,
        timestamp: Long
    ) {
        val targetMsg = database.getMessageById(messageId)
        val resolvedConvId = targetMsg?.conversationId ?: fallbackConversationId
        if (emoji.isNullOrBlank()) {
            database.removeReaction(messageId, reactorId)
        } else {
            val existing = database.getReaction(messageId, reactorId)
            if (existing != null && timestamp < existing.timestamp) {
                return // Ignore out-of-order older reaction update
            }
            database.upsertReaction(
                MessageReaction(
                    messageId = messageId,
                    conversationId = resolvedConvId,
                    reactorId = reactorId,
                    reactorName = reactorName.ifBlank { "ZeroTrace User" },
                    emoji = emoji,
                    timestamp = timestamp
                )
            )
        }
    }

    override suspend fun receiveIncomingMessage(message: Message, senderName: String?, senderHandle: String?) {
        val senderId = message.senderId
        val existingContact = database.getContact(senderId)
        if (existingContact?.isBlocked == true) {
            LocalMediaManager.deleteLocalVaultFile(
                com.connect.chat.ConnectApp.instance,
                message.mediaLocalPath
            )
            return
        }
        val cleanHandle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = senderHandle,
            internalUid = senderId
        ).takeIf { it.isNotBlank() }
        val parsedEmail = cleanHandle?.takeIf { it.contains("@") }?.lowercase() ?: ""
        val parsedPhone = cleanHandle?.takeIf { !it.contains("@") && !it.startsWith("@") } ?: ""
        val safeName = PublicIdentityUtils.resolvePublicDisplayName(
            senderName,
            fallback = cleanHandle ?: PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME,
            internalUid = senderId
        )

        if (existingContact == null) {
            database.saveContact(
                Contact(
                    id = senderId,
                    name = safeName,
                    phoneOrHandle = cleanHandle.orEmpty(),
                    email = parsedEmail,
                    phoneNumber = parsedPhone,
                    statusMessage = "Save contact to chat & call",
                    avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(senderId),
                    lastSeen = System.currentTimeMillis(),
                    isOnline = true,
                    isSaved = false
                )
            )
        } else {
            val updatedName = if (!senderName.isNullOrBlank() &&
                !PublicIdentityUtils.isInternalUidLike(senderName, senderId) &&
                (existingContact.name == "ZeroTrace User" || existingContact.name == "Connect User" || PublicIdentityUtils.isInternalUidLike(existingContact.name, existingContact.id))
            ) {
                senderName.trim()
            } else {
                PublicIdentityUtils.resolvePublicDisplayName(existingContact.name, internalUid = existingContact.id)
            }
            val existingSafeHandle = PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = existingContact.phoneOrHandle,
                email = existingContact.email,
                phoneNumber = existingContact.phoneNumber,
                internalUid = existingContact.id
            )
            val updatedHandle = if (cleanHandle != null && existingSafeHandle.isBlank()) {
                cleanHandle
            } else {
                existingSafeHandle
            }
            database.saveContact(
                existingContact.copy(
                    name = updatedName,
                    phoneOrHandle = updatedHandle,
                    email = existingContact.email.ifBlank { parsedEmail },
                    phoneNumber = existingContact.phoneNumber.ifBlank { parsedPhone },
                    avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(existingContact.id, existingContact.avatarSeed),
                    isOnline = true,
                    lastSeen = System.currentTimeMillis()
                )
            )
        }

        val existingConvId = database.getConversationIdByContact(senderId)
        val resolvedConvId = existingConvId ?: "conv_$senderId"

        if (existingConvId == null) {
            database.saveConversation(
                conversationId = resolvedConvId,
                contactId = senderId,
                lastMessage = message.content,
                timestamp = message.timestamp,
                unreadCount = 0,
                isPinned = false,
                lastMessageStatus = MessageStatus.DELIVERED
            )
        }

        database.saveMessage(
            message.copy(
                conversationId = resolvedConvId,
                status = MessageStatus.DELIVERED,
                isDeviceOnly = true
            )
        )
        database.incrementUnreadCount(resolvedConvId)
    }

    override suspend fun deleteMessageForMe(messageId: String, conversationId: String) {
        database.deleteMessage(messageId, conversationId)
    }

    override suspend fun deleteMessageByRemoteRevoke(targetMessageId: String, senderId: String) {
        database.deleteMessageByRemoteRevoke(targetMessageId, senderId)
    }

    override suspend fun ensureIncomingCallerContact(
        callerId: String,
        callerName: String,
        callerHandle: String,
        markSaved: Boolean
    ) {
        val existing = database.getContact(callerId)
        val cleanHandle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = callerHandle,
            internalUid = callerId
        ).takeIf { it.isNotBlank() }
        val parsedEmail = cleanHandle?.takeIf { it.contains("@") }?.lowercase() ?: ""
        val parsedPhone = cleanHandle?.takeIf { !it.contains("@") && !it.startsWith("@") } ?: ""
        val safeCallerName = PublicIdentityUtils.resolvePublicDisplayName(
            callerName,
            fallback = cleanHandle ?: PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME,
            internalUid = callerId
        )

        val saved = if (existing == null) {
            Contact(
                id = callerId,
                name = safeCallerName,
                phoneOrHandle = cleanHandle.orEmpty(),
                email = parsedEmail,
                phoneNumber = parsedPhone,
                statusMessage = "ZeroTrace User • Device-Only",
                avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(callerId),
                lastSeen = System.currentTimeMillis(),
                isOnline = true,
                isSaved = markSaved
            )
        } else {
            val existingSafeHandle = PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = existing.phoneOrHandle,
                email = existing.email,
                phoneNumber = existing.phoneNumber,
                internalUid = existing.id
            )
            existing.copy(
                name = PublicIdentityUtils.resolvePublicDisplayName(
                    callerName,
                    fallback = PublicIdentityUtils.resolvePublicDisplayName(existing.name, internalUid = existing.id),
                    internalUid = callerId
                ),
                phoneOrHandle = cleanHandle ?: existingSafeHandle,
                email = existing.email.ifBlank { parsedEmail },
                phoneNumber = existing.phoneNumber.ifBlank { parsedPhone },
                avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(existing.id, existing.avatarSeed),
                isOnline = true,
                lastSeen = System.currentTimeMillis(),
                isSaved = existing.isSaved || markSaved
            )
        }
        database.saveContact(saved)
        if (saved.isSaved && !saved.isBlocked && com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.firebaseRelay.syncContactRelationship(
                peerId = saved.id,
                approved = true,
                contact = saved
            )
        }
    }

    override suspend fun updateMessagesStatus(messageIds: List<String>, status: MessageStatus) {
        database.updateMessagesStatus(messageIds, status)
    }

    override suspend fun markIncomingMessagesReadAndGetIds(conversationId: String, senderId: String): List<String> {
        val ids = database.markIncomingMessagesRead(conversationId, senderId)
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.notificationManager.cancelConversationNotification(conversationId)
        }
        return ids
    }

    suspend fun getConversationIdForContact(contactId: String): String? =
        database.getConversationIdByContact(contactId)

    override suspend fun markConversationRead(conversationId: String) {
        database.markConversationRead(conversationId)
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.notificationManager.cancelConversationNotification(conversationId)
        }
    }

    override suspend fun setConversationArchived(conversationId: String, archived: Boolean) {
        database.setConversationArchived(conversationId, archived)
    }

    override suspend fun setConversationLocked(conversationId: String, locked: Boolean) {
        database.setConversationLocked(conversationId, locked)
    }

    override suspend fun setConversationPinned(conversationId: String, pinned: Boolean) {
        database.setConversationPinned(conversationId, pinned)
    }

    override suspend fun setConversationMuted(conversationId: String, muted: Boolean) {
        database.setConversationMuted(conversationId, muted)
    }

    override suspend fun setContactBlocked(contactId: String, blocked: Boolean) {
        database.setContactBlocked(contactId, blocked)
        if (com.connect.chat.ConnectApp.isInitialized) {
            val relay = com.connect.chat.ConnectApp.instance.firebaseRelay
            relay.syncContactBlock(contactId, blocked)
            if (blocked) {
                relay.syncContactRelationship(contactId, false)
            } else {
                val c = database.getContact(contactId)
                if (c?.isSaved == true) {
                    relay.syncContactRelationship(contactId, true)
                }
            }
        }
    }

    override suspend fun deleteConversation(conversationId: String) {
        database.deleteConversation(conversationId)
    }

    override suspend fun startOrGetConversation(contact: Contact): String {
        val existing = database.getContact(contact.id)
        val merged = mergeContactPreservingDetails(existing, contact)
        database.saveContact(merged)
        if (merged.isSaved && !merged.isBlocked && com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.firebaseRelay.syncContactRelationship(
                peerId = merged.id,
                approved = true,
                contact = merged
            )
        }
        val existingConvs = database.getAllConversations()
        val match = existingConvs.find { it.contactId == contact.id }
        if (match != null) {
            return match.id
        }

        val newConvId = "conv_" + contact.id
        database.saveConversation(
            conversationId = newConvId,
            contactId = contact.id,
            lastMessage = "Saved Contact • Ready to chat & call",
            timestamp = System.currentTimeMillis(),
            unreadCount = 0,
            isPinned = false,
            lastMessageStatus = MessageStatus.READ
        )
        return newConvId
    }

    override suspend fun recordCall(
        contactId: String,
        contactName: String,
        contactAvatarSeed: String,
        callType: CallType,
        direction: CallDirection,
        durationSeconds: Int
    ) {
        val record = CallRecord(
            id = UUID.randomUUID().toString(),
            contactId = contactId,
            contactName = contactName,
            contactAvatarSeed = contactAvatarSeed,
            callType = callType,
            direction = direction,
            timestamp = System.currentTimeMillis(),
            durationSeconds = durationSeconds
        )
        database.saveCallRecord(record)
    }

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
        val convId = if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
        val record = CallRecord(
            id = callId.ifBlank { UUID.randomUUID().toString() },
            contactId = convId,
            contactName = groupName.ifBlank { "ZeroTrace Group" },
            contactAvatarSeed = groupId,
            callType = callType,
            direction = direction,
            timestamp = System.currentTimeMillis(),
            durationSeconds = durationSeconds.coerceAtLeast(0),
            isGroup = true,
            groupId = groupId,
            participantCount = participantCount.coerceAtLeast(1),
            callStatus = callStatus
        )
        database.saveCallRecord(record)
    }

    override suspend fun deleteCallRecord(callId: String) {
        database.deleteCallRecord(callId)
    }

    override suspend fun deleteCallRecords(callIds: Collection<String>) {
        database.deleteCallRecords(callIds)
    }

    override suspend fun clearAllCallRecords() {
        database.clearAllCallRecords()
    }

    override suspend fun getSavedContacts(): List<Contact> =
        database.getAllContacts().filter { it.isSaved }

    override suspend fun createMyStatus(
        mediaType: StatusMediaType,
        textContent: String,
        caption: String,
        backgroundColorHex: String,
        mediaLocalPath: String?,
        mediaMimeType: String?,
        mediaSizeBytes: Long?,
        mediaDurationSeconds: Int?
    ): StatusItem {
        val currentUser = database.getCurrentUser()
        val now = System.currentTimeMillis()
        val handle = currentUser.email ?: currentUser.phoneNumber ?: currentUser.phoneOrHandle
        val item = StatusItem(
            id = UUID.randomUUID().toString(),
            ownerId = currentUser.id,
            ownerName = currentUser.name,
            ownerHandle = handle,
            ownerAvatarSeed = currentUser.avatarSeed,
            mediaType = mediaType,
            textContent = textContent,
            caption = caption,
            backgroundColorHex = backgroundColorHex,
            mediaLocalPath = mediaLocalPath,
            mediaMimeType = mediaMimeType,
            mediaSizeBytes = mediaSizeBytes,
            mediaDurationSeconds = mediaDurationSeconds,
            timestamp = now,
            expiresAt = now + 24L * 60L * 60L * 1000L,
            isViewed = true
        )
        database.saveStatus(item)
        return item
    }

    override suspend fun receiveIncomingStatus(
        status: StatusItem,
        senderName: String?,
        senderHandle: String?
    ): Boolean {
        val now = System.currentTimeMillis()
        if (status.expiresAt <= now) {
            status.mediaLocalPath?.let { path -> runCatching { java.io.File(path).delete() } }
            return false
        }

        // Saved Contacts Only check: reject & discard statuses from anyone not in saved contacts
        val savedContact = database.getContact(status.ownerId)
        if (savedContact == null || !savedContact.isSaved) {
            status.mediaLocalPath?.let { path -> runCatching { java.io.File(path).delete() } }
            return false
        }

        val resolved = status.copy(
            ownerName = savedContact.name.ifBlank { senderName ?: status.ownerName },
            ownerHandle = senderHandle?.takeIf { it.isNotBlank() } ?: savedContact.phoneOrHandle,
            ownerAvatarSeed = savedContact.avatarSeed.ifBlank { status.ownerId },
            isViewed = false
        )
        database.saveStatus(resolved)
        return true
    }

    override suspend fun markStatusViewed(statusId: String) {
        database.markStatusViewed(statusId)
    }

    override suspend fun deleteMyStatus(statusId: String) {
        database.deleteStatus(statusId)
    }

    override suspend fun deleteRemoteStatus(statusId: String, ownerId: String) {
        database.deleteStatusByOwner(statusId, ownerId)
    }

    override suspend fun clearDeviceData() {
        database.clearAllDeviceData()
    }

    override suspend fun clearAccountData() {
        database.clearAccountData()
    }

    override suspend fun seedSampleData() {
        database.seedSampleDataIfEmpty()
    }

    // --- Invite Friends Persistence ---

    fun getInvitationsFlow(inviterUid: String): Flow<List<InvitationRecord>> = flow {
        emit(database.getInvitationsForUser(inviterUid))
        database.dbChangeTrigger.conflate().collect {
            emit(database.getInvitationsForUser(inviterUid))
        }
    }.distinctUntilChanged()

    fun getInviteRedemptionsFlow(): Flow<List<InviteRedemptionEvent>> = flow {
        emit(database.getAllInviteRedemptions())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllInviteRedemptions())
        }
    }.distinctUntilChanged()

    suspend fun upsertInvitation(record: InvitationRecord) {
        database.upsertInvitation(record)
    }

    suspend fun getInvitationById(inviteId: String): InvitationRecord? =
        database.getInvitationById(inviteId)

    suspend fun getInvitationsForUser(inviterUid: String): List<InvitationRecord> =
        database.getInvitationsForUser(inviterUid)

    suspend fun getActiveInvitationForRecipientHash(
        inviterUid: String,
        recipientKeyHash: String
    ): InvitationRecord? = database.getActiveInvitationForRecipientHash(inviterUid, recipientKeyHash)

    suspend fun markInvitationRevoked(inviteId: String, revokedAt: Long = System.currentTimeMillis()) {
        database.markInvitationRevoked(inviteId, revokedAt)
    }

    suspend fun updateInvitationUsage(
        inviteId: String,
        usedCount: Int,
        lastUsedAt: Long,
        status: InviteStatus
    ) {
        database.updateInvitationUsage(inviteId, usedCount, lastUsedAt, status)
    }

    suspend fun upsertInviteRedemption(event: InviteRedemptionEvent) {
        database.upsertInviteRedemption(event)
    }

    /**
     * Merges remotely backed-up saved contacts and block flags into the local SQLite database
     * without overwriting richer local contact metadata or un-saving existing local contacts.
     */
    suspend fun mergeRemoteSavedContacts(
        remoteSaved: List<Contact>,
        remoteBlockedIds: Set<String>
    ) {
        for (remote in remoteSaved) {
            if (remote.id.isBlank() || remote.id in remoteBlockedIds) continue
            val existing = database.getContact(remote.id)
            val merged = mergeContactPreservingDetails(
                existing = existing,
                incoming = remote.copy(isSaved = true)
            )
            database.saveContact(merged)
        }
        for (blockedId in remoteBlockedIds) {
            if (blockedId.isBlank()) continue
            val existing = database.getContact(blockedId)
            if (existing != null && !existing.isBlocked) {
                database.setContactBlocked(blockedId, true)
            }
        }
    }

    /**
     * Saves an invited peer into the local Contact list AFTER explicit user consent,
     * strictly WITHOUT creating a Conversation or sending any automatic message.
     */
    suspend fun saveInvitedContactWithoutConversation(contact: Contact) {
        val existing = database.getContact(contact.id)
        val merged = mergeContactPreservingDetails(
            existing = existing,
            incoming = contact.copy(isSaved = true, isBlocked = false)
        ).copy(isBlocked = false)
        database.saveContact(merged)
        if (com.connect.chat.ConnectApp.isInitialized) {
            com.connect.chat.ConnectApp.instance.firebaseRelay.syncContactRelationship(
                peerId = merged.id,
                approved = true,
                contact = merged
            )
        }
    }

    // --- Group Messaging & Local Group Cache ---

    fun getGroupsFlow(): Flow<List<GroupInfo>> = flow {
        emit(database.getAllLocalGroups())
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllLocalGroups())
        }
    }.distinctUntilChanged()

    fun getGroupConversationsFlow(): Flow<List<Conversation>> = flow {
        emit(database.getAllConversations().filter { it.isGroup })
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllConversations().filter { it.isGroup })
        }
    }.distinctUntilChanged()

    fun getUnreadGroupCountFlow(): Flow<Int> = flow {
        emit(database.getAllConversations().filter { it.isGroup }.sumOf { it.unreadCount })
        database.dbChangeTrigger.conflate().collect {
            emit(database.getAllConversations().filter { it.isGroup }.sumOf { it.unreadCount })
        }
    }.distinctUntilChanged()

    fun getGroupMembersFlow(groupId: String): Flow<List<GroupMember>> = flow {
        emit(database.getLocalGroupMembers(groupId))
        database.dbChangeTrigger.conflate().collect {
            emit(database.getLocalGroupMembers(groupId))
        }
    }.distinctUntilChanged()

    fun getGroupBotsFlow(groupId: String): Flow<List<GroupBotMember>> = flow {
        emit(database.getLocalGroupBots(groupId))
        database.dbChangeTrigger.conflate().collect {
            emit(database.getLocalGroupBots(groupId))
        }
    }.distinctUntilChanged()

    fun getGroupPinnedMessagesFlow(groupId: String): Flow<List<GroupPinnedMessage>> = flow {
        emit(database.getLocalGroupPinnedMessages(groupId))
        database.dbChangeTrigger.conflate().collect {
            emit(database.getLocalGroupPinnedMessages(groupId))
        }
    }.distinctUntilChanged()

    suspend fun upsertLocalGroups(groups: List<GroupInfo>) {
        database.upsertLocalGroups(groups)
    }

    suspend fun upsertLocalGroup(group: GroupInfo) {
        database.upsertLocalGroup(group)
    }

    suspend fun upsertLocalGroupDetails(details: GroupDetailsPayload) {
        database.upsertLocalGroupDetails(details)
    }

    suspend fun getLocalGroupDetails(groupId: String): GroupDetailsPayload? {
        val group = database.getLocalGroupInfo(groupId) ?: return null
        val members = database.getLocalGroupMembers(groupId)
        val bots = database.getLocalGroupBots(groupId)
        val pinned = database.getLocalGroupPinnedMessages(groupId)
        return GroupDetailsPayload(
            group = group,
            myRole = group.myRole,
            notificationPref = group.notificationPref,
            members = members,
            bots = bots,
            pinnedMessages = pinned
        )
    }

    suspend fun updateGroupNotificationPref(groupId: String, pref: GroupNotificationPref) {
        database.updateLocalGroupNotificationPref(groupId, pref)
    }

    suspend fun saveGroupDraft(groupId: String, draft: String) {
        database.saveGroupDraft(groupId, draft)
    }

    suspend fun getGroupDraft(groupId: String): String =
        database.getGroupDraft(groupId)

    suspend fun deleteLocalGroup(groupId: String) {
        database.deleteLocalGroup(groupId)
    }

    suspend fun setAnnouncementAcknowledged(
        messageId: String,
        acknowledgedByCount: Int,
        hasAcknowledged: Boolean = true
    ) {
        database.setAnnouncementAcknowledged(messageId, acknowledgedByCount, hasAcknowledged)
    }

    suspend fun markGroupRead(groupId: String) {
        val convId = if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
        markConversationRead(convId)
    }

    override suspend fun saveLocalGroupMessage(groupId: String, message: Message) {
        val convId = if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
        if (database.getLocalGroupInfo(groupId) == null) {
            database.upsertLocalGroup(
                GroupInfo(
                    groupId = groupId,
                    name = "ZeroTrace Group",
                    lastMessageText = message.content,
                    lastMessageAt = message.timestamp
                )
            )
        }
        database.saveMessage(
            message.copy(
                conversationId = convId,
                groupId = groupId,
                isDeviceOnly = true
            )
        )
    }

    suspend fun syncGroupMessages(groupId: String, messages: List<Message>) {
        val convId = if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
        if (database.getLocalGroupInfo(groupId) == null) {
            database.upsertLocalGroup(
                GroupInfo(
                    groupId = groupId,
                    name = "ZeroTrace Group",
                    lastMessageText = messages.lastOrNull()?.content.orEmpty(),
                    lastMessageAt = messages.lastOrNull()?.timestamp ?: System.currentTimeMillis()
                )
            )
        }
        for (msg in messages) {
            val existing = database.getMessageById(msg.id)
            val merged = if (existing != null) {
                msg.copy(
                    conversationId = convId,
                    groupId = groupId,
                    mediaLocalPath = existing.mediaLocalPath ?: msg.mediaLocalPath,
                    hasAcknowledged = existing.hasAcknowledged || msg.hasAcknowledged,
                    acknowledgedByCount = maxOf(existing.acknowledgedByCount, msg.acknowledgedByCount),
                    isDeviceOnly = true
                )
            } else {
                msg.copy(
                    conversationId = convId,
                    groupId = groupId,
                    isDeviceOnly = true
                )
            }
            database.saveMessage(merged)
        }
    }

    override suspend fun receiveIncomingGroupMessage(
        message: Message,
        groupId: String,
        groupName: String?
    ) {
        val currentUser = database.getCurrentUser()
        val convId = if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
        val existingGroup = database.getLocalGroupInfo(groupId)
        if (existingGroup == null) {
            database.upsertLocalGroup(
                GroupInfo(
                    groupId = groupId,
                    name = groupName?.takeIf { it.isNotBlank() } ?: "ZeroTrace Group",
                    lastMessageText = message.content,
                    lastMessageAt = message.timestamp,
                    createdAt = message.timestamp,
                    updatedAt = message.timestamp
                )
            )
        }

        val alreadyExists = database.getMessageById(message.id) != null
        val isFromMe = message.senderId == currentUser.id && message.senderType == "HUMAN"

        database.saveMessage(
            message.copy(
                conversationId = convId,
                groupId = groupId,
                status = if (isFromMe) MessageStatus.SENT else MessageStatus.DELIVERED,
                isDeviceOnly = true
            )
        )

        if (!alreadyExists && !isFromMe) {
            database.incrementUnreadCount(convId)
        }
    }
}
