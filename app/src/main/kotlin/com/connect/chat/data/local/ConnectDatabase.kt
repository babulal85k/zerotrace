package com.connect.chat.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteMethod
import com.connect.chat.data.local.models.InviteRedemptionEvent
import com.connect.chat.data.local.models.InviteStatus
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.StorageStats
import com.connect.chat.data.local.models.User
import com.connect.chat.data.local.models.VaultCategory
import com.connect.chat.data.local.models.VaultFileItem
import com.connect.chat.data.invite.InviteTokenUtils
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * ConnectDatabase - Strict On-Device Local SQLite Database.
 * Ensures zero cloud persistence of chats and call records.
 */
class ConnectDatabase(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    dbName: String = DATABASE_NAME
) : SQLiteOpenHelper(context, dbName, null, DATABASE_VERSION) {

    private val _dbChangeTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    val dbChangeTrigger = _dbChangeTrigger.asSharedFlow()

    companion object {
        const val DATABASE_NAME = "connect_device_vault.db"
        const val DATABASE_VERSION = 8

        private const val TABLE_USERS = "users"
        private const val TABLE_CONTACTS = "contacts"
        private const val TABLE_CONVERSATIONS = "conversations"
        private const val TABLE_MESSAGES = "messages"
        private const val TABLE_CALL_RECORDS = "call_records"
        private const val TABLE_STATUSES = "statuses"
        private const val TABLE_VAULT_FILES = "vault_files"
        private const val TABLE_INVITATIONS = "invitations"
        private const val TABLE_INVITE_REDEMPTIONS = "invite_redemptions"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_USERS (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                phoneOrHandle TEXT NOT NULL,
                email TEXT NOT NULL DEFAULT '',
                phoneNumber TEXT NOT NULL DEFAULT '',
                statusMessage TEXT NOT NULL,
                avatarSeed TEXT NOT NULL,
                isOnline INTEGER NOT NULL DEFAULT 1,
                discoverabilityVisibility TEXT NOT NULL DEFAULT 'NOBODY',
                searchableByUsername INTEGER NOT NULL DEFAULT 1,
                searchableByEmail INTEGER NOT NULL DEFAULT 0,
                searchableByPhone INTEGER NOT NULL DEFAULT 0,
                contactDiscoveryEnabled INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_CONTACTS (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                phoneOrHandle TEXT NOT NULL,
                email TEXT NOT NULL DEFAULT '',
                phoneNumber TEXT NOT NULL DEFAULT '',
                statusMessage TEXT NOT NULL,
                avatarSeed TEXT NOT NULL,
                lastSeen INTEGER NOT NULL,
                isOnline INTEGER NOT NULL DEFAULT 0,
                isSaved INTEGER NOT NULL DEFAULT 1,
                isBlocked INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_CONVERSATIONS (
                id TEXT PRIMARY KEY,
                contactId TEXT NOT NULL,
                lastMessage TEXT NOT NULL,
                lastMessageTimestamp INTEGER NOT NULL,
                unreadCount INTEGER NOT NULL DEFAULT 0,
                isPinned INTEGER NOT NULL DEFAULT 0,
                isArchived INTEGER NOT NULL DEFAULT 0,
                isLocked INTEGER NOT NULL DEFAULT 0,
                isMuted INTEGER NOT NULL DEFAULT 0,
                lastMessageStatus TEXT NOT NULL DEFAULT 'READ',
                FOREIGN KEY (contactId) REFERENCES $TABLE_CONTACTS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_MESSAGES (
                id TEXT PRIMARY KEY,
                conversationId TEXT NOT NULL,
                senderId TEXT NOT NULL,
                receiverId TEXT NOT NULL,
                content TEXT NOT NULL,
                type TEXT NOT NULL DEFAULT 'TEXT',
                status TEXT NOT NULL DEFAULT 'SENT',
                timestamp INTEGER NOT NULL,
                mediaDurationSeconds INTEGER,
                mediaLocalPath TEXT,
                mediaFileName TEXT,
                mediaMimeType TEXT,
                mediaSizeBytes INTEGER,
                isDeviceOnly INTEGER NOT NULL DEFAULT 1,
                FOREIGN KEY (conversationId) REFERENCES $TABLE_CONVERSATIONS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_CALL_RECORDS (
                id TEXT PRIMARY KEY,
                contactId TEXT NOT NULL,
                contactName TEXT NOT NULL,
                contactAvatarSeed TEXT NOT NULL,
                callType TEXT NOT NULL,
                direction TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                durationSeconds INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_STATUSES (
                id TEXT PRIMARY KEY,
                ownerId TEXT NOT NULL,
                ownerName TEXT NOT NULL,
                ownerHandle TEXT NOT NULL DEFAULT '',
                ownerAvatarSeed TEXT NOT NULL,
                mediaType TEXT NOT NULL DEFAULT 'TEXT',
                textContent TEXT NOT NULL DEFAULT '',
                caption TEXT NOT NULL DEFAULT '',
                backgroundColorHex TEXT NOT NULL DEFAULT '#00897B',
                mediaLocalPath TEXT,
                mediaMimeType TEXT,
                mediaSizeBytes INTEGER,
                mediaDurationSeconds INTEGER,
                timestamp INTEGER NOT NULL,
                expiresAt INTEGER NOT NULL,
                isViewed INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_VAULT_FILES (
                id TEXT PRIMARY KEY,
                originalName TEXT NOT NULL,
                mimeType TEXT NOT NULL,
                category TEXT NOT NULL,
                encryptedPath TEXT NOT NULL,
                sizeBytes INTEGER NOT NULL,
                encryptedSizeBytes INTEGER NOT NULL,
                createdAt INTEGER NOT NULL,
                keyAlias TEXT NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_INVITATIONS (
                id TEXT PRIMARY KEY,
                token TEXT NOT NULL,
                tokenHash TEXT NOT NULL,
                referralCode TEXT NOT NULL,
                referralCodeHash TEXT NOT NULL,
                inviteUrl TEXT NOT NULL,
                inviterUid TEXT NOT NULL,
                inviterName TEXT NOT NULL,
                inviterAvatarSeed TEXT NOT NULL,
                method TEXT NOT NULL,
                recipientHint TEXT NOT NULL DEFAULT '',
                recipientKeyHash TEXT NOT NULL DEFAULT '',
                maxUses INTEGER NOT NULL DEFAULT 5,
                usedCount INTEGER NOT NULL DEFAULT 0,
                createdAt INTEGER NOT NULL,
                expiresAt INTEGER NOT NULL,
                revokedAt INTEGER,
                lastUsedAt INTEGER,
                status TEXT NOT NULL DEFAULT 'ACTIVE'
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_INVITE_REDEMPTIONS (
                id TEXT PRIMARY KEY,
                inviteId TEXT NOT NULL,
                accepterUid TEXT NOT NULL,
                accepterName TEXT NOT NULL,
                acceptedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // Create indexes for fast lookup
        db.execSQL("CREATE INDEX idx_messages_conversation ON $TABLE_MESSAGES (conversationId, timestamp)")
        db.execSQL("CREATE INDEX idx_conversations_timestamp ON $TABLE_CONVERSATIONS (lastMessageTimestamp DESC)")
        db.execSQL("CREATE INDEX idx_statuses_expires ON $TABLE_STATUSES (expiresAt, timestamp DESC)")
        db.execSQL("CREATE INDEX idx_vault_created ON $TABLE_VAULT_FILES (createdAt DESC)")
        db.execSQL("CREATE INDEX idx_invitations_created ON $TABLE_INVITATIONS (inviterUid, createdAt DESC)")
        db.execSQL("CREATE INDEX idx_invite_redemptions ON $TABLE_INVITE_REDEMPTIONS (inviteId, acceptedAt DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN email TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN phoneNumber TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN email TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN phoneNumber TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN isSaved INTEGER NOT NULL DEFAULT 1")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE_CONVERSATIONS ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_CONVERSATIONS ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE $TABLE_MESSAGES ADD COLUMN mediaFileName TEXT")
            db.execSQL("ALTER TABLE $TABLE_MESSAGES ADD COLUMN mediaMimeType TEXT")
            db.execSQL("ALTER TABLE $TABLE_MESSAGES ADD COLUMN mediaSizeBytes INTEGER")
        }
        if (oldVersion < 5) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_STATUSES (
                    id TEXT PRIMARY KEY,
                    ownerId TEXT NOT NULL,
                    ownerName TEXT NOT NULL,
                    ownerHandle TEXT NOT NULL DEFAULT '',
                    ownerAvatarSeed TEXT NOT NULL,
                    mediaType TEXT NOT NULL DEFAULT 'TEXT',
                    textContent TEXT NOT NULL DEFAULT '',
                    caption TEXT NOT NULL DEFAULT '',
                    backgroundColorHex TEXT NOT NULL DEFAULT '#00897B',
                    mediaLocalPath TEXT,
                    mediaMimeType TEXT,
                    mediaSizeBytes INTEGER,
                    mediaDurationSeconds INTEGER,
                    timestamp INTEGER NOT NULL,
                    expiresAt INTEGER NOT NULL,
                    isViewed INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_statuses_expires ON $TABLE_STATUSES (expiresAt, timestamp DESC)")
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE $TABLE_CONVERSATIONS ADD COLUMN isMuted INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_CONTACTS ADD COLUMN isBlocked INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_VAULT_FILES (
                    id TEXT PRIMARY KEY,
                    originalName TEXT NOT NULL,
                    mimeType TEXT NOT NULL,
                    category TEXT NOT NULL,
                    encryptedPath TEXT NOT NULL,
                    sizeBytes INTEGER NOT NULL,
                    encryptedSizeBytes INTEGER NOT NULL,
                    createdAt INTEGER NOT NULL,
                    keyAlias TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_vault_created ON $TABLE_VAULT_FILES (createdAt DESC)")
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN discoverabilityVisibility TEXT NOT NULL DEFAULT 'NOBODY'")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN searchableByUsername INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN searchableByEmail INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN searchableByPhone INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_USERS ADD COLUMN contactDiscoveryEnabled INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 8) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_INVITATIONS (
                    id TEXT PRIMARY KEY,
                    token TEXT NOT NULL,
                    tokenHash TEXT NOT NULL,
                    referralCode TEXT NOT NULL,
                    referralCodeHash TEXT NOT NULL,
                    inviteUrl TEXT NOT NULL,
                    inviterUid TEXT NOT NULL,
                    inviterName TEXT NOT NULL,
                    inviterAvatarSeed TEXT NOT NULL,
                    method TEXT NOT NULL,
                    recipientHint TEXT NOT NULL DEFAULT '',
                    recipientKeyHash TEXT NOT NULL DEFAULT '',
                    maxUses INTEGER NOT NULL DEFAULT 5,
                    usedCount INTEGER NOT NULL DEFAULT 0,
                    createdAt INTEGER NOT NULL,
                    expiresAt INTEGER NOT NULL,
                    revokedAt INTEGER,
                    lastUsedAt INTEGER,
                    status TEXT NOT NULL DEFAULT 'ACTIVE'
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_INVITE_REDEMPTIONS (
                    id TEXT PRIMARY KEY,
                    inviteId TEXT NOT NULL,
                    accepterUid TEXT NOT NULL,
                    accepterName TEXT NOT NULL,
                    acceptedAt INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_invitations_created ON $TABLE_INVITATIONS (inviterUid, createdAt DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_invite_redemptions ON $TABLE_INVITE_REDEMPTIONS (inviteId, acceptedAt DESC)")
        }
    }

    private fun notifyChanged() {
        _dbChangeTrigger.tryEmit(Unit)
    }

    // --- User Profile ---

    suspend fun getCurrentUser(): User = withContext(ioDispatcher) {
        val db = readableDatabase
        val cursor = db.query(TABLE_USERS, null, null, null, null, null, null, "1")
        cursor.use {
            if (it.moveToFirst()) {
                val visRaw = runCatching {
                    it.getString(it.getColumnIndexOrThrow("discoverabilityVisibility"))
                }.getOrDefault(DiscoverabilityVisibility.NOBODY.name)
                val visibility = runCatching {
                    DiscoverabilityVisibility.valueOf(visRaw)
                }.getOrDefault(DiscoverabilityVisibility.NOBODY)
                val disc = DiscoverabilitySettings(
                    visibility = visibility,
                    searchableByUsername = runCatching { it.getInt(it.getColumnIndexOrThrow("searchableByUsername")) == 1 }.getOrDefault(true),
                    searchableByEmail = runCatching { it.getInt(it.getColumnIndexOrThrow("searchableByEmail")) == 1 }.getOrDefault(false),
                    searchableByPhone = runCatching { it.getInt(it.getColumnIndexOrThrow("searchableByPhone")) == 1 }.getOrDefault(false),
                    contactDiscoveryEnabled = runCatching { it.getInt(it.getColumnIndexOrThrow("contactDiscoveryEnabled")) == 1 }.getOrDefault(false)
                )
                User(
                    id = it.getString(it.getColumnIndexOrThrow("id")),
                    name = it.getString(it.getColumnIndexOrThrow("name")),
                    phoneOrHandle = it.getString(it.getColumnIndexOrThrow("phoneOrHandle")),
                    email = it.getString(it.getColumnIndexOrThrow("email")).takeIf { s -> s.isNotBlank() },
                    phoneNumber = it.getString(it.getColumnIndexOrThrow("phoneNumber")).takeIf { s -> s.isNotBlank() },
                    statusMessage = it.getString(it.getColumnIndexOrThrow("statusMessage")),
                    avatarSeed = it.getString(it.getColumnIndexOrThrow("avatarSeed")),
                    isOnline = it.getInt(it.getColumnIndexOrThrow("isOnline")) == 1,
                    discoverability = disc
                )
            } else {
                // Initialize default user
                val defaultUser = User(
                    id = "usr_" + UUID.randomUUID().toString().substring(0, 8),
                    name = "You",
                    phoneOrHandle = "+1 555-0199",
                    statusMessage = "🔒 Storing chats strictly on this device",
                    avatarSeed = "my_avatar",
                    isOnline = true
                )
                saveUser(defaultUser)
                defaultUser
            }
        }
    }

    suspend fun saveUser(user: User): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", user.id)
            put("name", user.name)
            put("phoneOrHandle", user.phoneOrHandle)
            put("email", user.email ?: "")
            put("phoneNumber", user.phoneNumber ?: "")
            put("statusMessage", user.statusMessage)
            put("avatarSeed", user.avatarSeed)
            put("isOnline", if (user.isOnline) 1 else 0)
            put("discoverabilityVisibility", user.discoverability.visibility.name)
            put("searchableByUsername", if (user.discoverability.searchableByUsername) 1 else 0)
            put("searchableByEmail", if (user.discoverability.searchableByEmail) 1 else 0)
            put("searchableByPhone", if (user.discoverability.searchableByPhone) 1 else 0)
            put("contactDiscoveryEnabled", if (user.discoverability.contactDiscoveryEnabled) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_USERS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun replaceCurrentUser(user: User): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.delete(TABLE_USERS, null, null)
        val values = ContentValues().apply {
            put("id", user.id)
            put("name", user.name)
            put("phoneOrHandle", user.phoneOrHandle)
            put("email", user.email ?: "")
            put("phoneNumber", user.phoneNumber ?: "")
            put("statusMessage", user.statusMessage)
            put("avatarSeed", user.avatarSeed)
            put("isOnline", if (user.isOnline) 1 else 0)
            put("discoverabilityVisibility", user.discoverability.visibility.name)
            put("searchableByUsername", if (user.discoverability.searchableByUsername) 1 else 0)
            put("searchableByEmail", if (user.discoverability.searchableByEmail) 1 else 0)
            put("searchableByPhone", if (user.discoverability.searchableByPhone) 1 else 0)
            put("contactDiscoveryEnabled", if (user.discoverability.contactDiscoveryEnabled) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_USERS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    // --- Contacts ---

    suspend fun getAllContacts(): List<Contact> = withContext(ioDispatcher) {
        val list = mutableListOf<Contact>()
        val db = readableDatabase
        val cursor = db.query(TABLE_CONTACTS, null, null, null, null, null, "name ASC")
        cursor.use {
            while (it.moveToNext()) {
                list.add(cursorToContact(it))
            }
        }
        list
    }

    suspend fun saveContact(contact: Contact): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", contact.id)
            put("name", contact.name)
            put("phoneOrHandle", contact.phoneOrHandle)
            put("email", contact.email)
            put("phoneNumber", contact.phoneNumber)
            put("statusMessage", contact.statusMessage)
            put("avatarSeed", contact.avatarSeed)
            put("lastSeen", contact.lastSeen)
            put("isOnline", if (contact.isOnline) 1 else 0)
            put("isSaved", if (contact.isSaved) 1 else 0)
            put("isBlocked", if (contact.isBlocked) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_CONTACTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun setContactBlocked(contactId: String, blocked: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isBlocked", if (blocked) 1 else 0)
        }
        db.update(TABLE_CONTACTS, values, "id = ?", arrayOf(contactId))
        notifyChanged()
    }

    suspend fun getBlockedContacts(): List<Contact> = withContext(ioDispatcher) {
        val list = mutableListOf<Contact>()
        val db = readableDatabase
        db.query(TABLE_CONTACTS, null, "isBlocked = 1", null, null, null, "name ASC").use {
            while (it.moveToNext()) list.add(cursorToContact(it))
        }
        list
    }

    suspend fun markContactSaved(contactId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isSaved", 1)
        }
        db.update(TABLE_CONTACTS, values, "id = ?", arrayOf(contactId))
        notifyChanged()
    }

    suspend fun getContact(contactId: String): Contact? = withContext(ioDispatcher) {
        val db = readableDatabase
        val cursor = db.query(TABLE_CONTACTS, null, "id = ?", arrayOf(contactId), null, null, null, "1")
        cursor.use {
            if (it.moveToFirst()) cursorToContact(it) else null
        }
    }

    private fun cursorToContact(it: Cursor): Contact = Contact(
        id = it.getString(it.getColumnIndexOrThrow("id")),
        name = it.getString(it.getColumnIndexOrThrow("name")),
        phoneOrHandle = it.getString(it.getColumnIndexOrThrow("phoneOrHandle")),
        email = it.getString(it.getColumnIndexOrThrow("email")),
        phoneNumber = it.getString(it.getColumnIndexOrThrow("phoneNumber")),
        statusMessage = it.getString(it.getColumnIndexOrThrow("statusMessage")),
        avatarSeed = it.getString(it.getColumnIndexOrThrow("avatarSeed")),
        lastSeen = it.getLong(it.getColumnIndexOrThrow("lastSeen")),
        isOnline = it.getInt(it.getColumnIndexOrThrow("isOnline")) == 1,
        isSaved = it.getInt(it.getColumnIndexOrThrow("isSaved")) == 1,
        isBlocked = runCatching { it.getInt(it.getColumnIndexOrThrow("isBlocked")) == 1 }.getOrDefault(false)
    )

    suspend fun deleteContact(contactId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val convIds = mutableListOf<String>()
        db.query(TABLE_CONVERSATIONS, arrayOf("id"), "contactId = ?", arrayOf(contactId), null, null, null).use { c ->
            while (c.moveToNext()) convIds.add(c.getString(0))
        }
        convIds.forEach { convId ->
            db.delete(TABLE_MESSAGES, "conversationId = ?", arrayOf(convId))
        }
        db.delete(TABLE_CONVERSATIONS, "contactId = ?", arrayOf(contactId))
        db.delete(TABLE_CALL_RECORDS, "contactId = ?", arrayOf(contactId))
        db.delete(TABLE_STATUSES, "ownerId = ?", arrayOf(contactId))
        db.delete(TABLE_CONTACTS, "id = ?", arrayOf(contactId))
        notifyChanged()
    }

    // --- Conversations ---

    suspend fun getAllConversations(): List<Conversation> = withContext(ioDispatcher) {
        val list = mutableListOf<Conversation>()
        val db = readableDatabase
        val query = """
            SELECT c.id, c.contactId, c.lastMessage, c.lastMessageTimestamp, c.unreadCount, 
                   c.isPinned, c.isArchived, c.isLocked, c.isMuted, c.lastMessageStatus,
                   ct.name as contactName, ct.phoneOrHandle as contactPhone, ct.avatarSeed as contactAvatar, 
                   ct.isOnline as contactIsOnline
            FROM $TABLE_CONVERSATIONS c
            INNER JOIN $TABLE_CONTACTS ct ON c.contactId = ct.id
            ORDER BY c.isPinned DESC, c.lastMessageTimestamp DESC
        """.trimIndent()

        val cursor = db.rawQuery(query, null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    Conversation(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        contactId = it.getString(it.getColumnIndexOrThrow("contactId")),
                        contactName = it.getString(it.getColumnIndexOrThrow("contactName")),
                        contactPhoneOrHandle = it.getString(it.getColumnIndexOrThrow("contactPhone")),
                        contactAvatarSeed = it.getString(it.getColumnIndexOrThrow("contactAvatar")),
                        lastMessage = it.getString(it.getColumnIndexOrThrow("lastMessage")),
                        lastMessageTimestamp = it.getLong(it.getColumnIndexOrThrow("lastMessageTimestamp")),
                        unreadCount = it.getInt(it.getColumnIndexOrThrow("unreadCount")),
                        isPinned = it.getInt(it.getColumnIndexOrThrow("isPinned")) == 1,
                        isArchived = it.getInt(it.getColumnIndexOrThrow("isArchived")) == 1,
                        isLocked = it.getInt(it.getColumnIndexOrThrow("isLocked")) == 1,
                        isMuted = runCatching { it.getInt(it.getColumnIndexOrThrow("isMuted")) == 1 }.getOrDefault(false),
                        isOnline = it.getInt(it.getColumnIndexOrThrow("contactIsOnline")) == 1,
                        lastMessageStatus = try {
                            MessageStatus.valueOf(it.getString(it.getColumnIndexOrThrow("lastMessageStatus")))
                        } catch (e: Exception) {
                            MessageStatus.READ
                        }
                    )
                )
            }
        }
        list
    }

    suspend fun saveConversation(
        conversationId: String,
        contactId: String,
        lastMessage: String,
        timestamp: Long,
        unreadCount: Int = 0,
        isPinned: Boolean = false,
        isArchived: Boolean = false,
        isLocked: Boolean = false,
        isMuted: Boolean = false,
        lastMessageStatus: MessageStatus = MessageStatus.SENT
    ): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", conversationId)
            put("contactId", contactId)
            put("lastMessage", lastMessage)
            put("lastMessageTimestamp", timestamp)
            put("unreadCount", unreadCount)
            put("isPinned", if (isPinned) 1 else 0)
            put("isArchived", if (isArchived) 1 else 0)
            put("isLocked", if (isLocked) 1 else 0)
            put("isMuted", if (isMuted) 1 else 0)
            put("lastMessageStatus", lastMessageStatus.name)
        }
        db.insertWithOnConflict(TABLE_CONVERSATIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun setConversationMuted(conversationId: String, muted: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isMuted", if (muted) 1 else 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun getConversationById(conversationId: String): Conversation? = withContext(ioDispatcher) {
        getAllConversations().find { it.id == conversationId }
    }

    suspend fun setConversationArchived(conversationId: String, archived: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isArchived", if (archived) 1 else 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun setConversationLocked(conversationId: String, locked: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isLocked", if (locked) 1 else 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun setConversationPinned(conversationId: String, pinned: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isPinned", if (pinned) 1 else 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun markConversationRead(conversationId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("unreadCount", 0)
        }
        db.update(TABLE_CONVERSATIONS, values, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    suspend fun getConversationIdByContact(contactId: String): String? = withContext(ioDispatcher) {
        val db = readableDatabase
        db.query(
            TABLE_CONVERSATIONS,
            arrayOf("id"),
            "contactId = ?",
            arrayOf(contactId),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    suspend fun incrementUnreadCount(conversationId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.execSQL(
            "UPDATE $TABLE_CONVERSATIONS SET unreadCount = unreadCount + 1 WHERE id = ?",
            arrayOf(conversationId)
        )
        notifyChanged()
    }

    suspend fun deleteConversation(conversationId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.delete(TABLE_MESSAGES, "conversationId = ?", arrayOf(conversationId))
        db.delete(TABLE_CONVERSATIONS, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    // --- Messages (Device Only) ---

    suspend fun getMessagesForConversation(conversationId: String): List<Message> = withContext(ioDispatcher) {
        val list = mutableListOf<Message>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_MESSAGES,
            null,
            "conversationId = ?",
            arrayOf(conversationId),
            null,
            null,
            "timestamp ASC"
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    Message(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        conversationId = it.getString(it.getColumnIndexOrThrow("conversationId")),
                        senderId = it.getString(it.getColumnIndexOrThrow("senderId")),
                        receiverId = it.getString(it.getColumnIndexOrThrow("receiverId")),
                        content = it.getString(it.getColumnIndexOrThrow("content")),
                        type = try {
                            MessageType.valueOf(it.getString(it.getColumnIndexOrThrow("type")))
                        } catch (e: Exception) {
                            MessageType.TEXT
                        },
                        status = try {
                            MessageStatus.valueOf(it.getString(it.getColumnIndexOrThrow("status")))
                        } catch (e: Exception) {
                            MessageStatus.SENT
                        },
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp")),
                        mediaDurationSeconds = if (it.isNull(it.getColumnIndexOrThrow("mediaDurationSeconds"))) null else it.getInt(it.getColumnIndexOrThrow("mediaDurationSeconds")),
                        mediaLocalPath = it.getString(it.getColumnIndexOrThrow("mediaLocalPath")),
                        mediaFileName = it.getString(it.getColumnIndexOrThrow("mediaFileName")),
                        mediaMimeType = it.getString(it.getColumnIndexOrThrow("mediaMimeType")),
                        mediaSizeBytes = if (it.isNull(it.getColumnIndexOrThrow("mediaSizeBytes"))) null else it.getLong(it.getColumnIndexOrThrow("mediaSizeBytes")),
                        isDeviceOnly = it.getInt(it.getColumnIndexOrThrow("isDeviceOnly")) == 1
                    )
                )
            }
        }
        list
    }

    suspend fun saveMessage(message: Message): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", message.id)
            put("conversationId", message.conversationId)
            put("senderId", message.senderId)
            put("receiverId", message.receiverId)
            put("content", message.content)
            put("type", message.type.name)
            put("status", message.status.name)
            put("timestamp", message.timestamp)
            put("mediaDurationSeconds", message.mediaDurationSeconds)
            put("mediaLocalPath", message.mediaLocalPath)
            put("mediaFileName", message.mediaFileName)
            put("mediaMimeType", message.mediaMimeType)
            put("mediaSizeBytes", message.mediaSizeBytes)
            put("isDeviceOnly", if (message.isDeviceOnly) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_MESSAGES, null, values, SQLiteDatabase.CONFLICT_REPLACE)

        // Also update conversation snippet
        val convValues = ContentValues().apply {
            put("lastMessage", message.content)
            put("lastMessageTimestamp", message.timestamp)
            put("lastMessageStatus", message.status.name)
        }
        db.update(TABLE_CONVERSATIONS, convValues, "id = ?", arrayOf(message.conversationId))
        notifyChanged()
    }

    private fun statusRank(status: MessageStatus): Int = when (status) {
        MessageStatus.SENDING -> 0
        MessageStatus.SENT -> 1
        MessageStatus.DELIVERED -> 2
        MessageStatus.READ -> 3
    }

    suspend fun updateMessageStatus(messageId: String, status: MessageStatus): Unit =
        updateMessagesStatus(listOf(messageId), status)

    suspend fun updateMessagesStatus(messageIds: List<String>, newStatus: MessageStatus): Unit = withContext(ioDispatcher) {
        val cleanIds = messageIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanIds.isEmpty()) return@withContext

        val db = writableDatabase
        val affectedConversations = mutableSetOf<String>()
        var anyUpdated = false

        db.beginTransaction()
        try {
            val targetRank = statusRank(newStatus)
            for (msgId in cleanIds) {
                var convId: String? = null
                var currentStatus = MessageStatus.SENDING
                db.query(
                    TABLE_MESSAGES,
                    arrayOf("conversationId", "status"),
                    "id = ?",
                    arrayOf(msgId),
                    null,
                    null,
                    null,
                    "1"
                ).use { c ->
                    if (c.moveToFirst()) {
                        convId = c.getString(0)
                        currentStatus = try {
                            MessageStatus.valueOf(c.getString(1))
                        } catch (_: Exception) {
                            MessageStatus.SENT
                        }
                    }
                }

                if (convId != null && targetRank > statusRank(currentStatus)) {
                    val values = ContentValues().apply {
                        put("status", newStatus.name)
                    }
                    val rows = db.update(TABLE_MESSAGES, values, "id = ?", arrayOf(msgId))
                    if (rows > 0) {
                        anyUpdated = true
                        affectedConversations.add(convId)
                    }
                }
            }

            for (convId in affectedConversations) {
                db.query(
                    TABLE_MESSAGES,
                    arrayOf("status"),
                    "conversationId = ?",
                    arrayOf(convId),
                    null,
                    null,
                    "timestamp DESC",
                    "1"
                ).use { latest ->
                    if (latest.moveToFirst()) {
                        val convValues = ContentValues().apply {
                            put("lastMessageStatus", latest.getString(0))
                        }
                        db.update(TABLE_CONVERSATIONS, convValues, "id = ?", arrayOf(convId))
                    }
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        if (anyUpdated) {
            notifyChanged()
        }
    }

    suspend fun markIncomingMessagesRead(conversationId: String, peerId: String): List<String> = withContext(ioDispatcher) {
        val db = writableDatabase
        val readIds = mutableListOf<String>()
        var anyChanged = false

        db.beginTransaction()
        try {
            db.query(
                TABLE_MESSAGES,
                arrayOf("id"),
                "conversationId = ? AND senderId = ? AND status != ?",
                arrayOf(conversationId, peerId, MessageStatus.READ.name),
                null,
                null,
                "timestamp ASC"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    readIds.add(cursor.getString(0))
                }
            }

            if (readIds.isNotEmpty()) {
                val msgValues = ContentValues().apply {
                    put("status", MessageStatus.READ.name)
                }
                val updatedRows = db.update(
                    TABLE_MESSAGES,
                    msgValues,
                    "conversationId = ? AND senderId = ? AND status != ?",
                    arrayOf(conversationId, peerId, MessageStatus.READ.name)
                )
                if (updatedRows > 0) {
                    anyChanged = true
                }
            }

            val unreadRows = db.update(
                TABLE_CONVERSATIONS,
                ContentValues().apply { put("unreadCount", 0) },
                "id = ? AND unreadCount != 0",
                arrayOf(conversationId)
            )
            if (unreadRows > 0) {
                anyChanged = true
            }

            db.query(
                TABLE_MESSAGES,
                arrayOf("senderId", "status"),
                "conversationId = ?",
                arrayOf(conversationId),
                null,
                null,
                "timestamp DESC",
                "1"
            ).use { latest ->
                if (latest.moveToFirst() && latest.getString(0) == peerId) {
                    val convValues = ContentValues().apply {
                        put("lastMessageStatus", latest.getString(1))
                    }
                    db.update(TABLE_CONVERSATIONS, convValues, "id = ?", arrayOf(conversationId))
                }
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        if (anyChanged) {
            notifyChanged()
        }
        readIds
    }

    suspend fun deleteMessage(messageId: String, conversationId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.query(
            TABLE_MESSAGES,
            arrayOf("mediaLocalPath"),
            "id = ?",
            arrayOf(messageId),
            null,
            null,
            null,
            "1"
        ).use { c ->
            if (c.moveToFirst()) {
                LocalMediaManager.deleteLocalVaultFile(context, c.getString(0))
            }
        }
        db.delete(TABLE_MESSAGES, "id = ?", arrayOf(messageId))
        refreshConversationSnippet(db, conversationId)
        notifyChanged()
    }

    suspend fun deleteMessageByRemoteRevoke(targetMessageId: String, senderId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        var conversationId: String? = null
        var mediaPath: String? = null
        var matchesSender = false

        db.query(
            TABLE_MESSAGES,
            arrayOf("conversationId", "senderId", "mediaLocalPath"),
            "id = ?",
            arrayOf(targetMessageId),
            null,
            null,
            null,
            "1"
        ).use { c ->
            if (c.moveToFirst()) {
                conversationId = c.getString(0)
                matchesSender = c.getString(1) == senderId
                mediaPath = c.getString(2)
            }
        }

        val convId = conversationId
        if (matchesSender && convId != null) {
            LocalMediaManager.deleteLocalVaultFile(context, mediaPath)
            db.delete(TABLE_MESSAGES, "id = ?", arrayOf(targetMessageId))
            refreshConversationSnippet(db, convId)
            notifyChanged()
        }
    }

    private fun refreshConversationSnippet(db: SQLiteDatabase, conversationId: String) {
        db.query(
            TABLE_MESSAGES,
            arrayOf("content", "timestamp", "status"),
            "conversationId = ?",
            arrayOf(conversationId),
            null,
            null,
            "timestamp DESC",
            "1"
        ).use { latest ->
            val convValues = if (latest.moveToFirst()) {
                ContentValues().apply {
                    put("lastMessage", latest.getString(0))
                    put("lastMessageTimestamp", latest.getLong(1))
                    put("lastMessageStatus", latest.getString(2))
                }
            } else {
                ContentValues().apply {
                    put("lastMessage", "No messages")
                    put("unreadCount", 0)
                }
            }
            db.update(TABLE_CONVERSATIONS, convValues, "id = ?", arrayOf(conversationId))
        }
    }

    // --- Call Records ---

    suspend fun getAllCallRecords(): List<CallRecord> = withContext(ioDispatcher) {
        val list = mutableListOf<CallRecord>()
        val db = readableDatabase
        val cursor = db.query(TABLE_CALL_RECORDS, null, null, null, null, null, "timestamp DESC")
        cursor.use {
            while (it.moveToNext()) {
                list.add(
                    CallRecord(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        contactId = it.getString(it.getColumnIndexOrThrow("contactId")),
                        contactName = it.getString(it.getColumnIndexOrThrow("contactName")),
                        contactAvatarSeed = it.getString(it.getColumnIndexOrThrow("contactAvatarSeed")),
                        callType = try {
                            CallType.valueOf(it.getString(it.getColumnIndexOrThrow("callType")))
                        } catch (e: Exception) {
                            CallType.AUDIO
                        },
                        direction = try {
                            CallDirection.valueOf(it.getString(it.getColumnIndexOrThrow("direction")))
                        } catch (e: Exception) {
                            CallDirection.INCOMING
                        },
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp")),
                        durationSeconds = it.getInt(it.getColumnIndexOrThrow("durationSeconds"))
                    )
                )
            }
        }
        list
    }

    suspend fun saveCallRecord(record: CallRecord): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", record.id)
            put("contactId", record.contactId)
            put("contactName", record.contactName)
            put("contactAvatarSeed", record.contactAvatarSeed)
            put("callType", record.callType.name)
            put("direction", record.direction.name)
            put("timestamp", record.timestamp)
            put("durationSeconds", record.durationSeconds)
        }
        db.insertWithOnConflict(TABLE_CALL_RECORDS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun deleteCallRecord(callId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.delete(TABLE_CALL_RECORDS, "id = ?", arrayOf(callId))
        notifyChanged()
    }

    suspend fun deleteCallRecords(callIds: Collection<String>): Unit = withContext(ioDispatcher) {
        if (callIds.isEmpty()) return@withContext
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in callIds) {
                db.delete(TABLE_CALL_RECORDS, "id = ?", arrayOf(id))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    suspend fun clearAllCallRecords(): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.delete(TABLE_CALL_RECORDS, null, null)
        notifyChanged()
    }

    // --- Status Updates (24h, Saved Contacts Only) ---

    suspend fun saveStatus(status: StatusItem): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", status.id)
            put("ownerId", status.ownerId)
            put("ownerName", status.ownerName)
            put("ownerHandle", status.ownerHandle)
            put("ownerAvatarSeed", status.ownerAvatarSeed)
            put("mediaType", status.mediaType.name)
            put("textContent", status.textContent)
            put("caption", status.caption)
            put("backgroundColorHex", status.backgroundColorHex)
            put("mediaLocalPath", status.mediaLocalPath)
            put("mediaMimeType", status.mediaMimeType)
            if (status.mediaSizeBytes != null) put("mediaSizeBytes", status.mediaSizeBytes) else putNull("mediaSizeBytes")
            if (status.mediaDurationSeconds != null) put("mediaDurationSeconds", status.mediaDurationSeconds) else putNull("mediaDurationSeconds")
            put("timestamp", status.timestamp)
            put("expiresAt", status.expiresAt)
            put("isViewed", if (status.isViewed) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_STATUSES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun getActiveStatuses(now: Long = System.currentTimeMillis()): List<StatusItem> = withContext(ioDispatcher) {
        val wdb = writableDatabase
        wdb.delete(TABLE_STATUSES, "expiresAt <= ?", arrayOf(now.toString()))

        val list = mutableListOf<StatusItem>()
        val db = readableDatabase
        val cursor = db.query(
            TABLE_STATUSES,
            null,
            "expiresAt > ?",
            arrayOf(now.toString()),
            null,
            null,
            "timestamp ASC"
        )
        cursor.use {
            while (it.moveToNext()) {
                val sizeIdx = it.getColumnIndexOrThrow("mediaSizeBytes")
                val durIdx = it.getColumnIndexOrThrow("mediaDurationSeconds")
                list.add(
                    StatusItem(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        ownerId = it.getString(it.getColumnIndexOrThrow("ownerId")),
                        ownerName = it.getString(it.getColumnIndexOrThrow("ownerName")),
                        ownerHandle = it.getString(it.getColumnIndexOrThrow("ownerHandle")),
                        ownerAvatarSeed = it.getString(it.getColumnIndexOrThrow("ownerAvatarSeed")),
                        mediaType = try {
                            StatusMediaType.valueOf(it.getString(it.getColumnIndexOrThrow("mediaType")))
                        } catch (_: Exception) {
                            StatusMediaType.TEXT
                        },
                        textContent = it.getString(it.getColumnIndexOrThrow("textContent")),
                        caption = it.getString(it.getColumnIndexOrThrow("caption")),
                        backgroundColorHex = it.getString(it.getColumnIndexOrThrow("backgroundColorHex")),
                        mediaLocalPath = it.getString(it.getColumnIndexOrThrow("mediaLocalPath")),
                        mediaMimeType = it.getString(it.getColumnIndexOrThrow("mediaMimeType")),
                        mediaSizeBytes = if (!it.isNull(sizeIdx)) it.getLong(sizeIdx) else null,
                        mediaDurationSeconds = if (!it.isNull(durIdx)) it.getInt(durIdx) else null,
                        timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp")),
                        expiresAt = it.getLong(it.getColumnIndexOrThrow("expiresAt")),
                        isViewed = it.getInt(it.getColumnIndexOrThrow("isViewed")) == 1
                    )
                )
            }
        }
        list
    }

    suspend fun markStatusViewed(statusId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isViewed", 1)
        }
        db.update(TABLE_STATUSES, values, "id = ?", arrayOf(statusId))
        notifyChanged()
    }

    suspend fun deleteStatus(statusId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.delete(TABLE_STATUSES, "id = ?", arrayOf(statusId))
        notifyChanged()
    }

    suspend fun deleteStatusByOwner(statusId: String, ownerId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val rows = db.delete(TABLE_STATUSES, "id = ? AND ownerId = ?", arrayOf(statusId, ownerId))
        if (rows > 0) {
            notifyChanged()
        }
    }

    // --- Vault & Storage Statistics ---

    suspend fun saveVaultFile(item: VaultFileItem): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", item.id)
            put("originalName", item.originalName)
            put("mimeType", item.mimeType)
            put("category", item.category.name)
            put("encryptedPath", item.encryptedPath)
            put("sizeBytes", item.sizeBytes)
            put("encryptedSizeBytes", item.encryptedSizeBytes)
            put("createdAt", item.createdAt)
            put("keyAlias", item.keyAlias)
        }
        db.insertWithOnConflict(TABLE_VAULT_FILES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun getAllVaultFiles(): List<VaultFileItem> = withContext(ioDispatcher) {
        val list = mutableListOf<VaultFileItem>()
        val db = readableDatabase
        db.query(TABLE_VAULT_FILES, null, null, null, null, null, "createdAt DESC").use { c ->
            while (c.moveToNext()) {
                val path = c.getString(c.getColumnIndexOrThrow("encryptedPath"))
                if (java.io.File(path).exists()) {
                    list.add(
                        VaultFileItem(
                            id = c.getString(c.getColumnIndexOrThrow("id")),
                            originalName = c.getString(c.getColumnIndexOrThrow("originalName")),
                            mimeType = c.getString(c.getColumnIndexOrThrow("mimeType")),
                            category = runCatching {
                                VaultCategory.valueOf(c.getString(c.getColumnIndexOrThrow("category")))
                            }.getOrDefault(VaultCategory.PROTECTED),
                            encryptedPath = path,
                            sizeBytes = c.getLong(c.getColumnIndexOrThrow("sizeBytes")),
                            encryptedSizeBytes = c.getLong(c.getColumnIndexOrThrow("encryptedSizeBytes")),
                            createdAt = c.getLong(c.getColumnIndexOrThrow("createdAt")),
                            keyAlias = c.getString(c.getColumnIndexOrThrow("keyAlias"))
                        )
                    )
                }
            }
        }
        list
    }

    suspend fun deleteVaultFile(item: VaultFileItem): Unit = withContext(ioDispatcher) {
        VaultCryptoManager.deleteEncryptedFile(item)
        writableDatabase.delete(TABLE_VAULT_FILES, "id = ?", arrayOf(item.id))
        notifyChanged()
    }

    suspend fun getAllMediaMessages(): List<Message> = withContext(ioDispatcher) {
        val list = mutableListOf<Message>()
        val db = readableDatabase
        db.query(
            TABLE_MESSAGES,
            null,
            "mediaLocalPath IS NOT NULL AND mediaLocalPath != ''",
            null,
            null,
            null,
            "timestamp DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val path = cursor.getString(cursor.getColumnIndexOrThrow("mediaLocalPath"))
                if (!path.isNullOrBlank() && java.io.File(path).exists()) {
                    list.add(
                        Message(
                            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                            conversationId = cursor.getString(cursor.getColumnIndexOrThrow("conversationId")),
                            senderId = cursor.getString(cursor.getColumnIndexOrThrow("senderId")),
                            receiverId = cursor.getString(cursor.getColumnIndexOrThrow("receiverId")),
                            content = cursor.getString(cursor.getColumnIndexOrThrow("content")),
                            type = runCatching { MessageType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow("type"))) }.getOrDefault(MessageType.FILE),
                            status = runCatching { MessageStatus.valueOf(cursor.getString(cursor.getColumnIndexOrThrow("status"))) }.getOrDefault(MessageStatus.SENT),
                            timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp")),
                            mediaDurationSeconds = if (cursor.isNull(cursor.getColumnIndexOrThrow("mediaDurationSeconds"))) null else cursor.getInt(cursor.getColumnIndexOrThrow("mediaDurationSeconds")),
                            mediaLocalPath = path,
                            mediaFileName = cursor.getString(cursor.getColumnIndexOrThrow("mediaFileName")),
                            mediaMimeType = cursor.getString(cursor.getColumnIndexOrThrow("mediaMimeType")),
                            mediaSizeBytes = if (cursor.isNull(cursor.getColumnIndexOrThrow("mediaSizeBytes"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("mediaSizeBytes")),
                            isDeviceOnly = cursor.getInt(cursor.getColumnIndexOrThrow("isDeviceOnly")) == 1
                        )
                    )
                }
            }
        }
        list
    }

    suspend fun searchMessages(queryText: String, limit: Int = 50): List<Pair<Message, Conversation>> = withContext(ioDispatcher) {
        val trimmed = queryText.trim()
        if (trimmed.isBlank()) return@withContext emptyList()
        val conversationsMap = getAllConversations().associateBy { it.id }
        val results = mutableListOf<Pair<Message, Conversation>>()
        val db = readableDatabase
        db.query(
            TABLE_MESSAGES,
            null,
            "(content LIKE ? OR mediaFileName LIKE ?) AND type != ?",
            arrayOf("%$trimmed%", "%$trimmed%", MessageType.SYSTEM.name),
            null,
            null,
            "timestamp DESC",
            limit.toString()
        ).use { it ->
            while (it.moveToNext()) {
                val convId = it.getString(it.getColumnIndexOrThrow("conversationId"))
                val conv = conversationsMap[convId] ?: continue
                if (conv.isLocked) continue // Do not leak locked chat contents in search
                val msg = Message(
                    id = it.getString(it.getColumnIndexOrThrow("id")),
                    conversationId = convId,
                    senderId = it.getString(it.getColumnIndexOrThrow("senderId")),
                    receiverId = it.getString(it.getColumnIndexOrThrow("receiverId")),
                    content = it.getString(it.getColumnIndexOrThrow("content")),
                    type = runCatching { MessageType.valueOf(it.getString(it.getColumnIndexOrThrow("type"))) }.getOrDefault(MessageType.TEXT),
                    status = runCatching { MessageStatus.valueOf(it.getString(it.getColumnIndexOrThrow("status"))) }.getOrDefault(MessageStatus.SENT),
                    timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp")),
                    mediaDurationSeconds = if (it.isNull(it.getColumnIndexOrThrow("mediaDurationSeconds"))) null else it.getInt(it.getColumnIndexOrThrow("mediaDurationSeconds")),
                    mediaLocalPath = it.getString(it.getColumnIndexOrThrow("mediaLocalPath")),
                    mediaFileName = it.getString(it.getColumnIndexOrThrow("mediaFileName")),
                    mediaMimeType = it.getString(it.getColumnIndexOrThrow("mediaMimeType")),
                    mediaSizeBytes = if (it.isNull(it.getColumnIndexOrThrow("mediaSizeBytes"))) null else it.getLong(it.getColumnIndexOrThrow("mediaSizeBytes")),
                    isDeviceOnly = it.getInt(it.getColumnIndexOrThrow("isDeviceOnly")) == 1
                )
                results.add(msg to conv)
            }
        }
        results
    }

    suspend fun pruneExpiredMessages(conversationId: String, maxAgeMillis: Long): Int = withContext(ioDispatcher) {
        if (maxAgeMillis <= 0L) return@withContext 0
        val cutoff = System.currentTimeMillis() - maxAgeMillis
        val db = writableDatabase
        val mediaPaths = mutableListOf<String>()
        db.query(
            TABLE_MESSAGES,
            arrayOf("mediaLocalPath"),
            "conversationId = ? AND timestamp <= ?",
            arrayOf(conversationId, cutoff.toString()),
            null,
            null,
            null
        ).use { c ->
            while (c.moveToNext()) {
                c.getString(0)?.takeIf { it.isNotBlank() }?.let { mediaPaths.add(it) }
            }
        }
        val deleted = db.delete(
            TABLE_MESSAGES,
            "conversationId = ? AND timestamp <= ?",
            arrayOf(conversationId, cutoff.toString())
        )
        if (deleted > 0) {
            mediaPaths.forEach { LocalMediaManager.deleteLocalVaultFile(context, it) }
            refreshConversationSnippet(db, conversationId)
            notifyChanged()
        }
        deleted
    }

    suspend fun getStorageStats(): StorageStats = withContext(ioDispatcher) {
        val db = readableDatabase
        var msgCount = 0
        var convCount = 0
        var callCount = 0
        var vaultCount = 0
        var vaultBytes = 0L

        db.rawQuery("SELECT COUNT(*) FROM $TABLE_MESSAGES", null).use {
            if (it.moveToFirst()) msgCount = it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_CONVERSATIONS", null).use {
            if (it.moveToFirst()) convCount = it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_CALL_RECORDS", null).use {
            if (it.moveToFirst()) callCount = it.getInt(0)
        }
        db.rawQuery("SELECT COUNT(*), COALESCE(SUM(encryptedSizeBytes), 0) FROM $TABLE_VAULT_FILES", null).use {
            if (it.moveToFirst()) {
                vaultCount = it.getInt(0)
                vaultBytes = it.getLong(1)
            }
        }

        val chatMediaBytes = LocalMediaManager.mediaDir(context).walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }

        val dbFile = context.getDatabasePath(DATABASE_NAME)
        val sizeBytes = if (dbFile.exists()) dbFile.length() else 0L

        StorageStats(
            totalMessagesOnDevice = msgCount,
            totalConversations = convCount,
            totalCallRecords = callCount,
            databaseSizeBytes = sizeBytes,
            cloudRetentionBytes = 0L,
            vaultEncryptedFilesCount = vaultCount,
            vaultEncryptedBytes = vaultBytes,
            chatMediaBytes = chatMediaBytes
        )
    }

    suspend fun clearAllDeviceData(): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.execSQL("DELETE FROM $TABLE_MESSAGES")
        db.execSQL("DELETE FROM $TABLE_CONVERSATIONS")
        db.execSQL("DELETE FROM $TABLE_CALL_RECORDS")
        db.execSQL("DELETE FROM $TABLE_STATUSES")
        db.execSQL("DELETE FROM $TABLE_VAULT_FILES")
        db.execSQL("DELETE FROM $TABLE_INVITATIONS")
        db.execSQL("DELETE FROM $TABLE_INVITE_REDEMPTIONS")
        db.execSQL("VACUUM")
        LocalMediaManager.clearAllLocalMedia(context)
        VaultCryptoManager.clearAllEncryptedFiles(context)
        notifyChanged()
    }

    // --- Seeding default contacts & chats on first install ---

    suspend fun seedSampleDataIfEmpty() = withContext(ioDispatcher) {
        val contacts = getAllContacts()
        if (contacts.isNotEmpty()) return@withContext

        val now = System.currentTimeMillis()
        val c1 = Contact(
            id = "c_sarah",
            name = "Sarah Jenkins",
            phoneOrHandle = "+1 555-0142",
            statusMessage = "Working remotely • ZeroTrace User",
            avatarSeed = "sarah",
            lastSeen = now - 1000 * 60 * 5,
            isOnline = true
        )
        val c2 = Contact(
            id = "c_alex",
            name = "Alex Rivera",
            phoneOrHandle = "+1 555-0178",
            statusMessage = "Coffee & Code ☕",
            avatarSeed = "alex",
            lastSeen = now - 1000 * 60 * 45,
            isOnline = false
        )
        val c3 = Contact(
            id = "c_connect_team",
            name = "ZeroTrace Security Bot",
            phoneOrHandle = "zerotrace.system",
            statusMessage = "All chats stored only on your device 🛡️",
            avatarSeed = "bot",
            lastSeen = now,
            isOnline = true
        )

        saveContact(c1)
        saveContact(c2)
        saveContact(c3)

        // Seed conversations
        val conv1Id = "conv_sarah"
        val conv2Id = "conv_alex"
        val conv3Id = "conv_bot"

        saveConversation(
            conversationId = conv3Id,
            contactId = c3.id,
            lastMessage = "Welcome! Your chats are stored on your device only. Firebase is used for real-time relay.",
            timestamp = now - 1000 * 60 * 60 * 2,
            unreadCount = 0,
            isPinned = true,
            lastMessageStatus = MessageStatus.READ
        )

        saveConversation(
            conversationId = conv1Id,
            contactId = c1.id,
            lastMessage = "Can we test the video call feature now?",
            timestamp = now - 1000 * 60 * 12,
            unreadCount = 1,
            isPinned = false,
            lastMessageStatus = MessageStatus.DELIVERED
        )

        saveConversation(
            conversationId = conv2Id,
            contactId = c2.id,
            lastMessage = "Sounds good! Catch you later.",
            timestamp = now - 1000 * 60 * 120,
            unreadCount = 0,
            isPinned = false,
            lastMessageStatus = MessageStatus.READ
        )

        // Seed messages for Bot conversation
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv3Id,
                senderId = c3.id,
                receiverId = "me",
                content = "Welcome to ZeroTrace! 🚀\n\nThis app is built with a zero-cloud-storage architecture. All your messages, contacts, and logs reside solely in your phone's local storage.",
                type = MessageType.TEXT,
                status = MessageStatus.READ,
                timestamp = now - 1000 * 60 * 60 * 3,
                isDeviceOnly = true
            )
        )
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv3Id,
                senderId = c3.id,
                receiverId = "me",
                content = "Firebase is utilized exclusively as a real-time transit pipe for message delivery and WebRTC call signaling. Once delivered, messages are pruned from the transit queue.",
                type = MessageType.TEXT,
                status = MessageStatus.READ,
                timestamp = now - 1000 * 60 * 60 * 2,
                isDeviceOnly = true
            )
        )

        // Seed messages for Sarah
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv1Id,
                senderId = "me",
                receiverId = c1.id,
                content = "Hey Sarah! Have you checked out the new ZeroTrace app?",
                type = MessageType.TEXT,
                status = MessageStatus.READ,
                timestamp = now - 1000 * 60 * 25,
                isDeviceOnly = true
            )
        )
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv1Id,
                senderId = c1.id,
                receiverId = "me",
                content = "Yes! I love that my data is saved only on my phone without being retained in the cloud.",
                type = MessageType.TEXT,
                status = MessageStatus.READ,
                timestamp = now - 1000 * 60 * 20,
                isDeviceOnly = true
            )
        )
        saveMessage(
            Message(
                id = UUID.randomUUID().toString(),
                conversationId = conv1Id,
                senderId = c1.id,
                receiverId = "me",
                content = "Can we test the video call feature now?",
                type = MessageType.TEXT,
                status = MessageStatus.DELIVERED,
                timestamp = now - 1000 * 60 * 12,
                isDeviceOnly = true
            )
        )

        // Seed call history
        saveCallRecord(
            CallRecord(
                id = UUID.randomUUID().toString(),
                contactId = c1.id,
                contactName = c1.name,
                contactAvatarSeed = c1.avatarSeed,
                callType = CallType.VIDEO,
                direction = CallDirection.INCOMING,
                timestamp = now - 1000 * 60 * 60 * 24,
                durationSeconds = 245
            )
        )
        saveCallRecord(
            CallRecord(
                id = UUID.randomUUID().toString(),
                contactId = c2.id,
                contactName = c2.name,
                contactAvatarSeed = c2.avatarSeed,
                callType = CallType.AUDIO,
                direction = CallDirection.OUTGOING,
                timestamp = now - 1000 * 60 * 60 * 48,
                durationSeconds = 112
            )
        )
        saveCallRecord(
            CallRecord(
                id = UUID.randomUUID().toString(),
                contactId = c1.id,
                contactName = c1.name,
                contactAvatarSeed = c1.avatarSeed,
                callType = CallType.AUDIO,
                direction = CallDirection.MISSED,
                timestamp = now - 1000 * 60 * 60 * 72,
                durationSeconds = 0
            )
        )
    }

    // --- Invitations & Usage Tracking ---

    suspend fun upsertInvitation(record: InvitationRecord) = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", record.id)
            put("token", record.token)
            put("tokenHash", record.tokenHash)
            put("referralCode", record.referralCode)
            put("referralCodeHash", record.referralCodeHash)
            put("inviteUrl", record.inviteUrl)
            put("inviterUid", record.inviterUid)
            put("inviterName", record.inviterName)
            put("inviterAvatarSeed", record.inviterAvatarSeed)
            put("method", record.method.name)
            put("recipientHint", record.recipientHint)
            put("recipientKeyHash", record.recipientKeyHash)
            put("maxUses", record.maxUses)
            put("usedCount", record.usedCount)
            put("createdAt", record.createdAt)
            put("expiresAt", record.expiresAt)
            if (record.revokedAt != null) put("revokedAt", record.revokedAt) else putNull("revokedAt")
            if (record.lastUsedAt != null) put("lastUsedAt", record.lastUsedAt) else putNull("lastUsedAt")
            put("status", record.effectiveStatus().name)
        }
        db.insertWithOnConflict(TABLE_INVITATIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun getInvitationsForUser(inviterUid: String): List<InvitationRecord> = withContext(ioDispatcher) {
        val db = readableDatabase
        val list = mutableListOf<InvitationRecord>()
        val selection = if (inviterUid.isBlank()) null else "inviterUid = ?"
        val args = if (inviterUid.isBlank()) null else arrayOf(inviterUid)
        db.query(
            TABLE_INVITATIONS,
            null,
            selection,
            args,
            null,
            null,
            "createdAt DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToInvitation(cursor))
            }
        }
        list
    }

    suspend fun getInvitationById(inviteId: String): InvitationRecord? = withContext(ioDispatcher) {
        val db = readableDatabase
        db.query(
            TABLE_INVITATIONS,
            null,
            "id = ?",
            arrayOf(inviteId),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) cursorToInvitation(cursor) else null
        }
    }

    suspend fun getActiveInvitationForRecipientHash(
        inviterUid: String,
        recipientKeyHash: String,
        now: Long = System.currentTimeMillis()
    ): InvitationRecord? = withContext(ioDispatcher) {
        if (recipientKeyHash.isBlank()) return@withContext null
        val db = readableDatabase
        db.query(
            TABLE_INVITATIONS,
            null,
            "inviterUid = ? AND recipientKeyHash = ?",
            arrayOf(inviterUid, recipientKeyHash),
            null,
            null,
            "createdAt DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val rec = cursorToInvitation(cursor)
                if (rec.effectiveStatus(now) == InviteStatus.ACTIVE) {
                    return@withContext rec
                }
            }
        }
        null
    }

    suspend fun markInvitationRevoked(inviteId: String, revokedAt: Long = System.currentTimeMillis()) =
        withContext(ioDispatcher) {
            val db = writableDatabase
            val values = ContentValues().apply {
                put("status", InviteStatus.REVOKED.name)
                put("revokedAt", revokedAt)
            }
            db.update(TABLE_INVITATIONS, values, "id = ?", arrayOf(inviteId))
            notifyChanged()
        }

    suspend fun updateInvitationUsage(
        inviteId: String,
        usedCount: Int,
        lastUsedAt: Long,
        status: InviteStatus
    ) = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("usedCount", usedCount)
            put("lastUsedAt", lastUsedAt)
            put("status", status.name)
        }
        db.update(TABLE_INVITATIONS, values, "id = ?", arrayOf(inviteId))
        notifyChanged()
    }

    suspend fun upsertInviteRedemption(event: InviteRedemptionEvent) = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", event.id)
            put("inviteId", event.inviteId)
            put("accepterUid", event.accepterUid)
            put("accepterName", event.accepterName)
            put("acceptedAt", event.acceptedAt)
        }
        db.insertWithOnConflict(TABLE_INVITE_REDEMPTIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun getAllInviteRedemptions(): List<InviteRedemptionEvent> = withContext(ioDispatcher) {
        val db = readableDatabase
        val list = mutableListOf<InviteRedemptionEvent>()
        db.query(
            TABLE_INVITE_REDEMPTIONS,
            null,
            null,
            null,
            null,
            null,
            "acceptedAt DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    InviteRedemptionEvent(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        inviteId = c.getString(c.getColumnIndexOrThrow("inviteId")),
                        accepterUid = c.getString(c.getColumnIndexOrThrow("accepterUid")),
                        accepterName = c.getString(c.getColumnIndexOrThrow("accepterName")),
                        acceptedAt = c.getLong(c.getColumnIndexOrThrow("acceptedAt"))
                    )
                )
            }
        }
        list
    }

    private fun cursorToInvitation(cursor: Cursor): InvitationRecord {
        val methodRaw = cursor.getString(cursor.getColumnIndexOrThrow("method"))
        val statusRaw = cursor.getString(cursor.getColumnIndexOrThrow("status"))
        val revokedIdx = cursor.getColumnIndexOrThrow("revokedAt")
        val lastUsedIdx = cursor.getColumnIndexOrThrow("lastUsedAt")
        val revokedAt = if (cursor.isNull(revokedIdx)) null else cursor.getLong(revokedIdx)
        val lastUsedAt = if (cursor.isNull(lastUsedIdx)) null else cursor.getLong(lastUsedIdx)
        val expiresAt = cursor.getLong(cursor.getColumnIndexOrThrow("expiresAt"))
        val usedCount = cursor.getInt(cursor.getColumnIndexOrThrow("usedCount"))
        val maxUses = cursor.getInt(cursor.getColumnIndexOrThrow("maxUses"))
        val storedStatus = runCatching { InviteStatus.valueOf(statusRaw) }.getOrDefault(InviteStatus.ACTIVE)
        val effectiveStatus = InviteTokenUtils.resolveStatus(
            status = storedStatus,
            revokedAt = revokedAt,
            expiresAt = expiresAt,
            usedCount = usedCount,
            maxUses = maxUses
        )
        return InvitationRecord(
            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
            token = cursor.getString(cursor.getColumnIndexOrThrow("token")),
            tokenHash = cursor.getString(cursor.getColumnIndexOrThrow("tokenHash")),
            referralCode = cursor.getString(cursor.getColumnIndexOrThrow("referralCode")),
            referralCodeHash = cursor.getString(cursor.getColumnIndexOrThrow("referralCodeHash")),
            inviteUrl = cursor.getString(cursor.getColumnIndexOrThrow("inviteUrl")),
            inviterUid = cursor.getString(cursor.getColumnIndexOrThrow("inviterUid")),
            inviterName = cursor.getString(cursor.getColumnIndexOrThrow("inviterName")),
            inviterAvatarSeed = cursor.getString(cursor.getColumnIndexOrThrow("inviterAvatarSeed")),
            method = runCatching { InviteMethod.valueOf(methodRaw) }.getOrDefault(InviteMethod.LINK),
            recipientHint = cursor.getString(cursor.getColumnIndexOrThrow("recipientHint")),
            recipientKeyHash = cursor.getString(cursor.getColumnIndexOrThrow("recipientKeyHash")),
            maxUses = maxUses,
            usedCount = usedCount,
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("createdAt")),
            expiresAt = expiresAt,
            revokedAt = revokedAt,
            lastUsedAt = lastUsedAt,
            status = effectiveStatus
        )
    }
}
