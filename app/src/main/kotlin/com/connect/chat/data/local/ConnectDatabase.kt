package com.connect.chat.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SQLiteOpenHelper
import com.connect.chat.data.local.models.BotType
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallRecord
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.Conversation
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.GroupBotMember
import com.connect.chat.data.local.models.GroupDetailsPayload
import com.connect.chat.data.local.models.GroupInfo
import com.connect.chat.data.local.models.GroupMember
import com.connect.chat.data.local.models.GroupNotificationPref
import com.connect.chat.data.local.models.GroupPermissionLevel
import com.connect.chat.data.local.models.GroupPinnedMessage
import com.connect.chat.data.local.models.GroupRole
import com.connect.chat.data.local.models.GroupSettings
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteMethod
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
    private val dbName: String = DATABASE_NAME,
    private val keyManager: DatabaseKeyManager = DatabaseKeyManager.default(context)
) {

    private val openLock = Any()

    @Volatile
    private var openHelper: SQLiteOpenHelper? = null

    @Volatile
    private var activeKeyLiteral: ByteArray? = null

    private val _dbChangeTrigger = MutableSharedFlow<Unit>(extraBufferCapacity = 64)
    val dbChangeTrigger = _dbChangeTrigger.asSharedFlow()

    val readableDatabase: SQLiteDatabase
        get() = getOrCreateOpenHelper().readableDatabase

    val writableDatabase: SQLiteDatabase
        get() = getOrCreateOpenHelper().writableDatabase

    fun close() {
        synchronized(openLock) {
            runCatching { openHelper?.close() }
            openHelper = null
            DatabaseKeyManager.zeroBytes(activeKeyLiteral)
            activeKeyLiteral = null
        }
    }

    private fun getOrCreateOpenHelper(): SQLiteOpenHelper {
        openHelper?.let { return it }
        return synchronized(openLock) {
            openHelper?.let { return@synchronized it }
            val keyLiteral = DatabaseMigrationManager.ensureEncryptedDatabaseReady(
                context = context,
                dbName = dbName,
                keyManager = keyManager
            )
            val helper = object : SQLiteOpenHelper(
                context,
                dbName,
                keyLiteral,
                null,
                DATABASE_VERSION,
                0,
                DatabaseMigrationManager.nonDestructiveErrorHandler,
                null,
                true
            ) {
                override fun onCreate(db: SQLiteDatabase) {
                    this@ConnectDatabase.onCreate(db)
                }

                override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
                    this@ConnectDatabase.onUpgrade(db, oldVersion, newVersion)
                }
            }
            activeKeyLiteral = keyLiteral
            openHelper = helper
            helper
        }
    }

    companion object {
        const val DATABASE_NAME = "connect_device_vault.db"
        const val DATABASE_VERSION = 12

        private const val TABLE_USERS = "users"
        private const val TABLE_CONTACTS = "contacts"
        private const val TABLE_CONVERSATIONS = "conversations"
        private const val TABLE_MESSAGES = "messages"
        private const val TABLE_MESSAGE_REACTIONS = "message_reactions"
        private const val TABLE_CALL_RECORDS = "call_records"
        private const val TABLE_STATUSES = "statuses"
        private const val TABLE_VAULT_FILES = "vault_files"
        private const val TABLE_INVITATIONS = "invitations"
        private const val TABLE_INVITE_REDEMPTIONS = "invite_redemptions"
        private const val TABLE_LOCAL_GROUPS = "local_groups"
        private const val TABLE_LOCAL_GROUP_MEMBERS = "local_group_members"
        private const val TABLE_GROUP_PINNED_MESSAGES = "group_pinned_messages"
    }

    private fun onCreate(db: SQLiteDatabase) {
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
                isBlocked INTEGER NOT NULL DEFAULT 0,
                isFavorite INTEGER NOT NULL DEFAULT 0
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
                isGroup INTEGER NOT NULL DEFAULT 0,
                groupId TEXT,
                myGroupRole TEXT,
                memberCount INTEGER NOT NULL DEFAULT 0,
                botsEnabled INTEGER NOT NULL DEFAULT 1,
                groupCategory TEXT NOT NULL DEFAULT 'GENERAL',
                groupDescription TEXT NOT NULL DEFAULT '',
                notificationPref TEXT NOT NULL DEFAULT 'ALL',
                pinnedMessageId TEXT,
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
                replyToMessageId TEXT,
                replySenderName TEXT,
                replyPreview TEXT,
                replyType TEXT,
                editedAt INTEGER,
                isForwarded INTEGER NOT NULL DEFAULT 0,
                forwardedFromName TEXT,
                isPinned INTEGER NOT NULL DEFAULT 0,
                pinnedAt INTEGER,
                senderType TEXT NOT NULL DEFAULT 'HUMAN',
                botId TEXT,
                botOwnerAdminId TEXT,
                senderDisplayName TEXT,
                isAnnouncement INTEGER NOT NULL DEFAULT 0,
                acknowledgedByCount INTEGER NOT NULL DEFAULT 0,
                hasAcknowledged INTEGER NOT NULL DEFAULT 0,
                groupId TEXT,
                FOREIGN KEY (conversationId) REFERENCES $TABLE_CONVERSATIONS(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_MESSAGE_REACTIONS (
                messageId TEXT NOT NULL,
                conversationId TEXT NOT NULL,
                reactorId TEXT NOT NULL,
                reactorName TEXT NOT NULL DEFAULT '',
                emoji TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                PRIMARY KEY (messageId, reactorId)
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
                durationSeconds INTEGER NOT NULL DEFAULT 0,
                isGroup INTEGER NOT NULL DEFAULT 0,
                groupId TEXT,
                participantCount INTEGER NOT NULL DEFAULT 1,
                callStatus TEXT NOT NULL DEFAULT ''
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

        db.execSQL(
            """
            CREATE TABLE $TABLE_LOCAL_GROUPS (
                groupId TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL DEFAULT 'GENERAL',
                avatarUrl TEXT NOT NULL DEFAULT '',
                ownerUid TEXT NOT NULL DEFAULT '',
                memberCount INTEGER NOT NULL DEFAULT 1,
                botCount INTEGER NOT NULL DEFAULT 0,
                botsEnabled INTEGER NOT NULL DEFAULT 1,
                requireJoinApproval INTEGER NOT NULL DEFAULT 0,
                whoCanSendMessages TEXT NOT NULL DEFAULT 'ALL_MEMBERS',
                whoCanAddMembers TEXT NOT NULL DEFAULT 'ADMINS_ONLY',
                whoCanEditInfo TEXT NOT NULL DEFAULT 'ADMINS_ONLY',
                whoCanInvite TEXT NOT NULL DEFAULT 'ADMINS_ONLY',
                whoCanPinAnnouncements TEXT NOT NULL DEFAULT 'ADMINS_ONLY',
                myRole TEXT NOT NULL DEFAULT 'MEMBER',
                notificationPref TEXT NOT NULL DEFAULT 'ALL',
                lastMessageText TEXT NOT NULL DEFAULT '',
                lastMessageAt INTEGER NOT NULL DEFAULT 0,
                pinnedMessageId TEXT NOT NULL DEFAULT '',
                draftText TEXT NOT NULL DEFAULT '',
                createdAt INTEGER NOT NULL DEFAULT 0,
                updatedAt INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_LOCAL_GROUP_MEMBERS (
                groupId TEXT NOT NULL,
                uid TEXT NOT NULL,
                displayName TEXT NOT NULL,
                username TEXT NOT NULL DEFAULT '',
                avatarSeed TEXT NOT NULL DEFAULT '',
                role TEXT NOT NULL DEFAULT 'MEMBER',
                isBot INTEGER NOT NULL DEFAULT 0,
                botType TEXT NOT NULL DEFAULT '',
                ownerAdminId TEXT NOT NULL DEFAULT '',
                joinedAt INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (groupId, uid)
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE $TABLE_GROUP_PINNED_MESSAGES (
                groupId TEXT NOT NULL,
                messageId TEXT NOT NULL,
                pinnedBy TEXT NOT NULL DEFAULT '',
                pinnedByName TEXT NOT NULL DEFAULT '',
                senderName TEXT NOT NULL DEFAULT '',
                previewText TEXT NOT NULL DEFAULT '',
                pinnedAt INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (groupId, messageId)
            )
            """.trimIndent()
        )

        // Create indexes for fast lookup
        db.execSQL("CREATE INDEX idx_messages_conversation ON $TABLE_MESSAGES (conversationId, timestamp)")
        db.execSQL("CREATE INDEX idx_messages_pinned ON $TABLE_MESSAGES (conversationId, isPinned, pinnedAt DESC)")
        db.execSQL("CREATE INDEX idx_reactions_conv ON $TABLE_MESSAGE_REACTIONS (conversationId, messageId)")
        db.execSQL("CREATE INDEX idx_conversations_timestamp ON $TABLE_CONVERSATIONS (lastMessageTimestamp DESC)")
        db.execSQL("CREATE INDEX idx_statuses_expires ON $TABLE_STATUSES (expiresAt, timestamp DESC)")
        db.execSQL("CREATE INDEX idx_vault_created ON $TABLE_VAULT_FILES (createdAt DESC)")
        db.execSQL("CREATE INDEX idx_invitations_created ON $TABLE_INVITATIONS (inviterUid, createdAt DESC)")
        db.execSQL("CREATE INDEX idx_invite_redemptions ON $TABLE_INVITE_REDEMPTIONS (inviteId, acceptedAt DESC)")
        db.execSQL("CREATE INDEX idx_local_groups_updated ON $TABLE_LOCAL_GROUPS (lastMessageAt DESC, updatedAt DESC)")
        db.execSQL("CREATE INDEX idx_call_records_timestamp ON $TABLE_CALL_RECORDS (timestamp DESC)")
        db.execSQL("CREATE INDEX idx_call_records_group ON $TABLE_CALL_RECORDS (isGroup, groupId, timestamp DESC)")
    }

    private fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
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
        if (oldVersion < 9) {
            ensureColumnExists(db, TABLE_CONTACTS, "isFavorite", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_MESSAGES, "replyToMessageId", "TEXT")
            ensureColumnExists(db, TABLE_MESSAGES, "replySenderName", "TEXT")
            ensureColumnExists(db, TABLE_MESSAGES, "replyPreview", "TEXT")
            ensureColumnExists(db, TABLE_MESSAGES, "replyType", "TEXT")
            ensureColumnExists(db, TABLE_MESSAGES, "editedAt", "INTEGER")
            ensureColumnExists(db, TABLE_MESSAGES, "isForwarded", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_MESSAGES, "forwardedFromName", "TEXT")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_MESSAGE_REACTIONS (
                    messageId TEXT NOT NULL,
                    conversationId TEXT NOT NULL,
                    reactorId TEXT NOT NULL,
                    reactorName TEXT NOT NULL DEFAULT '',
                    emoji TEXT NOT NULL,
                    timestamp INTEGER NOT NULL,
                    PRIMARY KEY (messageId, reactorId)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_reactions_conv ON $TABLE_MESSAGE_REACTIONS (conversationId, messageId)")
        }
        if (oldVersion < 10) {
            ensureColumnExists(db, TABLE_MESSAGES, "isPinned", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_MESSAGES, "pinnedAt", "INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_pinned ON $TABLE_MESSAGES (conversationId, isPinned, pinnedAt DESC)")
        }
        if (oldVersion < 11) {
            ensureColumnExists(db, TABLE_CONVERSATIONS, "isGroup", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_CONVERSATIONS, "groupId", "TEXT")
            ensureColumnExists(db, TABLE_CONVERSATIONS, "myGroupRole", "TEXT")
            ensureColumnExists(db, TABLE_CONVERSATIONS, "memberCount", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_CONVERSATIONS, "botsEnabled", "INTEGER NOT NULL DEFAULT 1")
            ensureColumnExists(db, TABLE_CONVERSATIONS, "groupCategory", "TEXT NOT NULL DEFAULT 'GENERAL'")
            ensureColumnExists(db, TABLE_CONVERSATIONS, "groupDescription", "TEXT NOT NULL DEFAULT ''")
            ensureColumnExists(db, TABLE_CONVERSATIONS, "notificationPref", "TEXT NOT NULL DEFAULT 'ALL'")
            ensureColumnExists(db, TABLE_CONVERSATIONS, "pinnedMessageId", "TEXT")

            ensureColumnExists(db, TABLE_MESSAGES, "senderType", "TEXT NOT NULL DEFAULT 'HUMAN'")
            ensureColumnExists(db, TABLE_MESSAGES, "botId", "TEXT")
            ensureColumnExists(db, TABLE_MESSAGES, "botOwnerAdminId", "TEXT")
            ensureColumnExists(db, TABLE_MESSAGES, "senderDisplayName", "TEXT")
            ensureColumnExists(db, TABLE_MESSAGES, "isAnnouncement", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_MESSAGES, "acknowledgedByCount", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_MESSAGES, "hasAcknowledged", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_MESSAGES, "groupId", "TEXT")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_LOCAL_GROUPS (
                    groupId TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    description TEXT NOT NULL DEFAULT '',
                    category TEXT NOT NULL DEFAULT 'GENERAL',
                    avatarUrl TEXT NOT NULL DEFAULT '',
                    ownerUid TEXT NOT NULL DEFAULT '',
                    memberCount INTEGER NOT NULL DEFAULT 1,
                    botCount INTEGER NOT NULL DEFAULT 0,
                    botsEnabled INTEGER NOT NULL DEFAULT 1,
                    requireJoinApproval INTEGER NOT NULL DEFAULT 0,
                    whoCanSendMessages TEXT NOT NULL DEFAULT 'ALL_MEMBERS',
                    whoCanAddMembers TEXT NOT NULL DEFAULT 'ADMINS_ONLY',
                    whoCanEditInfo TEXT NOT NULL DEFAULT 'ADMINS_ONLY',
                    whoCanInvite TEXT NOT NULL DEFAULT 'ADMINS_ONLY',
                    whoCanPinAnnouncements TEXT NOT NULL DEFAULT 'ADMINS_ONLY',
                    myRole TEXT NOT NULL DEFAULT 'MEMBER',
                    notificationPref TEXT NOT NULL DEFAULT 'ALL',
                    lastMessageText TEXT NOT NULL DEFAULT '',
                    lastMessageAt INTEGER NOT NULL DEFAULT 0,
                    pinnedMessageId TEXT NOT NULL DEFAULT '',
                    draftText TEXT NOT NULL DEFAULT '',
                    createdAt INTEGER NOT NULL DEFAULT 0,
                    updatedAt INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_LOCAL_GROUP_MEMBERS (
                    groupId TEXT NOT NULL,
                    uid TEXT NOT NULL,
                    displayName TEXT NOT NULL,
                    username TEXT NOT NULL DEFAULT '',
                    avatarSeed TEXT NOT NULL DEFAULT '',
                    role TEXT NOT NULL DEFAULT 'MEMBER',
                    isBot INTEGER NOT NULL DEFAULT 0,
                    botType TEXT NOT NULL DEFAULT '',
                    ownerAdminId TEXT NOT NULL DEFAULT '',
                    joinedAt INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (groupId, uid)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_GROUP_PINNED_MESSAGES (
                    groupId TEXT NOT NULL,
                    messageId TEXT NOT NULL,
                    pinnedBy TEXT NOT NULL DEFAULT '',
                    pinnedByName TEXT NOT NULL DEFAULT '',
                    senderName TEXT NOT NULL DEFAULT '',
                    previewText TEXT NOT NULL DEFAULT '',
                    pinnedAt INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY (groupId, messageId)
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_local_groups_updated ON $TABLE_LOCAL_GROUPS (lastMessageAt DESC, updatedAt DESC)")
        }
        if (oldVersion < 12) {
            ensureColumnExists(db, TABLE_CALL_RECORDS, "isGroup", "INTEGER NOT NULL DEFAULT 0")
            ensureColumnExists(db, TABLE_CALL_RECORDS, "groupId", "TEXT")
            ensureColumnExists(db, TABLE_CALL_RECORDS, "participantCount", "INTEGER NOT NULL DEFAULT 1")
            ensureColumnExists(db, TABLE_CALL_RECORDS, "callStatus", "TEXT NOT NULL DEFAULT ''")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_call_records_timestamp ON $TABLE_CALL_RECORDS (timestamp DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_call_records_group ON $TABLE_CALL_RECORDS (isGroup, groupId, timestamp DESC)")
        }
    }

    private fun ensureColumnExists(
        db: SQLiteDatabase,
        tableName: String,
        columnName: String,
        columnDefinition: String
    ) {
        val existingColumns = HashSet<String>()
        db.rawQuery("PRAGMA table_info($tableName)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) {
                    existingColumns.add(cursor.getString(nameIdx))
                }
            }
        }
        if (columnName !in existingColumns) {
            db.execSQL("ALTER TABLE $tableName ADD COLUMN $columnName $columnDefinition")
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
            put("isFavorite", if (contact.isFavorite) 1 else 0)
        }
        db.insertWithOnConflict(TABLE_CONTACTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun setContactFavorite(contactId: String, favorite: Boolean): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isFavorite", if (favorite) 1 else 0)
        }
        db.update(TABLE_CONTACTS, values, "id = ?", arrayOf(contactId))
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
        isBlocked = runCatching { it.getInt(it.getColumnIndexOrThrow("isBlocked")) == 1 }.getOrDefault(false),
        isFavorite = runCatching { it.getInt(it.getColumnIndexOrThrow("isFavorite")) == 1 }.getOrDefault(false)
    )

    suspend fun deleteContact(contactId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val convIds = mutableListOf<String>()
        db.query(TABLE_CONVERSATIONS, arrayOf("id"), "contactId = ?", arrayOf(contactId), null, null, null).use { c ->
            while (c.moveToNext()) convIds.add(c.getString(0))
        }
        convIds.forEach { convId ->
            db.delete(TABLE_MESSAGE_REACTIONS, "conversationId = ?", arrayOf(convId))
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
                   c.isGroup, c.groupId, c.myGroupRole, c.memberCount, c.botsEnabled,
                   c.groupCategory, c.groupDescription, c.notificationPref, c.pinnedMessageId,
                   COALESCE(lg.name, ct.name, 'ZeroTrace Chat') as contactName,
                   COALESCE(lg.category, ct.phoneOrHandle, '') as contactPhone,
                   COALESCE(lg.avatarUrl, ct.avatarSeed, c.id) as contactAvatar,
                   COALESCE(ct.isOnline, 0) as contactIsOnline
            FROM $TABLE_CONVERSATIONS c
            LEFT JOIN $TABLE_CONTACTS ct ON c.contactId = ct.id
            LEFT JOIN $TABLE_LOCAL_GROUPS lg ON c.groupId = lg.groupId
            WHERE c.isGroup = 1 OR ct.id IS NOT NULL
            ORDER BY c.isPinned DESC, c.lastMessageTimestamp DESC
        """.trimIndent()

        val cursor = db.rawQuery(query, null)
        cursor.use {
            while (it.moveToNext()) {
                val isGroupCol = it.getColumnIndex("isGroup")
                val groupIdCol = it.getColumnIndex("groupId")
                val myRoleCol = it.getColumnIndex("myGroupRole")
                val memberCountCol = it.getColumnIndex("memberCount")
                val botsEnabledCol = it.getColumnIndex("botsEnabled")
                val groupCategoryCol = it.getColumnIndex("groupCategory")
                val groupDescCol = it.getColumnIndex("groupDescription")
                val notifPrefCol = it.getColumnIndex("notificationPref")
                val pinnedMsgCol = it.getColumnIndex("pinnedMessageId")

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
                        },
                        isGroup = isGroupCol >= 0 && it.getInt(isGroupCol) == 1,
                        groupId = if (groupIdCol >= 0 && !it.isNull(groupIdCol)) it.getString(groupIdCol) else null,
                        myGroupRole = if (myRoleCol >= 0 && !it.isNull(myRoleCol)) it.getString(myRoleCol) else null,
                        memberCount = if (memberCountCol >= 0 && !it.isNull(memberCountCol)) it.getInt(memberCountCol) else 0,
                        botsEnabled = if (botsEnabledCol >= 0 && !it.isNull(botsEnabledCol)) it.getInt(botsEnabledCol) == 1 else true,
                        groupCategory = if (groupCategoryCol >= 0 && !it.isNull(groupCategoryCol)) it.getString(groupCategoryCol) else "GENERAL",
                        groupDescription = if (groupDescCol >= 0 && !it.isNull(groupDescCol)) it.getString(groupDescCol) else "",
                        notificationPref = if (notifPrefCol >= 0 && !it.isNull(notifPrefCol)) it.getString(notifPrefCol) else "ALL",
                        pinnedMessageId = if (pinnedMsgCol >= 0 && !it.isNull(pinnedMsgCol)) it.getString(pinnedMsgCol) else null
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
        db.delete(TABLE_MESSAGE_REACTIONS, "conversationId = ?", arrayOf(conversationId))
        db.delete(TABLE_MESSAGES, "conversationId = ?", arrayOf(conversationId))
        db.delete(TABLE_CONVERSATIONS, "id = ?", arrayOf(conversationId))
        notifyChanged()
    }

    // --- Messages (Device Only) ---

    private fun cursorToMessage(it: Cursor): Message {
        val durIdx = it.getColumnIndexOrThrow("mediaDurationSeconds")
        val sizeIdx = it.getColumnIndexOrThrow("mediaSizeBytes")
        val replyTypeIdx = it.getColumnIndex("replyType")
        val editedAtIdx = it.getColumnIndex("editedAt")
        val replyIdIdx = it.getColumnIndex("replyToMessageId")
        val replySenderIdx = it.getColumnIndex("replySenderName")
        val replyPreviewIdx = it.getColumnIndex("replyPreview")
        val isForwardedIdx = it.getColumnIndex("isForwarded")
        val forwardedFromIdx = it.getColumnIndex("forwardedFromName")
        val isPinnedIdx = it.getColumnIndex("isPinned")
        val pinnedAtIdx = it.getColumnIndex("pinnedAt")
        val senderTypeIdx = it.getColumnIndex("senderType")
        val botIdIdx = it.getColumnIndex("botId")
        val botOwnerIdx = it.getColumnIndex("botOwnerAdminId")
        val senderDispIdx = it.getColumnIndex("senderDisplayName")
        val isAnnIdx = it.getColumnIndex("isAnnouncement")
        val ackCountIdx = it.getColumnIndex("acknowledgedByCount")
        val hasAckIdx = it.getColumnIndex("hasAcknowledged")
        val groupIdIdx = it.getColumnIndex("groupId")

        val replyTypeRaw = if (replyTypeIdx >= 0 && !it.isNull(replyTypeIdx)) it.getString(replyTypeIdx) else null
        return Message(
            id = it.getString(it.getColumnIndexOrThrow("id")),
            conversationId = it.getString(it.getColumnIndexOrThrow("conversationId")),
            senderId = it.getString(it.getColumnIndexOrThrow("senderId")),
            receiverId = it.getString(it.getColumnIndexOrThrow("receiverId")),
            content = it.getString(it.getColumnIndexOrThrow("content")),
            type = runCatching { MessageType.valueOf(it.getString(it.getColumnIndexOrThrow("type"))) }
                .getOrDefault(MessageType.TEXT),
            status = runCatching { MessageStatus.valueOf(it.getString(it.getColumnIndexOrThrow("status"))) }
                .getOrDefault(MessageStatus.SENT),
            timestamp = it.getLong(it.getColumnIndexOrThrow("timestamp")),
            mediaDurationSeconds = if (it.isNull(durIdx)) null else it.getInt(durIdx),
            mediaLocalPath = it.getString(it.getColumnIndexOrThrow("mediaLocalPath")),
            mediaFileName = it.getString(it.getColumnIndexOrThrow("mediaFileName")),
            mediaMimeType = it.getString(it.getColumnIndexOrThrow("mediaMimeType")),
            mediaSizeBytes = if (it.isNull(sizeIdx)) null else it.getLong(sizeIdx),
            isDeviceOnly = it.getInt(it.getColumnIndexOrThrow("isDeviceOnly")) == 1,
            replyToMessageId = if (replyIdIdx >= 0 && !it.isNull(replyIdIdx)) it.getString(replyIdIdx) else null,
            replySenderName = if (replySenderIdx >= 0 && !it.isNull(replySenderIdx)) it.getString(replySenderIdx) else null,
            replyPreview = if (replyPreviewIdx >= 0 && !it.isNull(replyPreviewIdx)) it.getString(replyPreviewIdx) else null,
            replyType = replyTypeRaw?.let { raw -> runCatching { MessageType.valueOf(raw) }.getOrNull() },
            editedAt = if (editedAtIdx >= 0 && !it.isNull(editedAtIdx)) it.getLong(editedAtIdx) else null,
            isForwarded = if (isForwardedIdx >= 0 && !it.isNull(isForwardedIdx)) it.getInt(isForwardedIdx) == 1 else false,
            forwardedFromName = if (forwardedFromIdx >= 0 && !it.isNull(forwardedFromIdx)) it.getString(forwardedFromIdx) else null,
            isPinned = if (isPinnedIdx >= 0 && !it.isNull(isPinnedIdx)) it.getInt(isPinnedIdx) == 1 else false,
            pinnedAt = if (pinnedAtIdx >= 0 && !it.isNull(pinnedAtIdx)) it.getLong(pinnedAtIdx) else null,
            senderType = if (senderTypeIdx >= 0 && !it.isNull(senderTypeIdx)) it.getString(senderTypeIdx) else "HUMAN",
            botId = if (botIdIdx >= 0 && !it.isNull(botIdIdx)) it.getString(botIdIdx) else null,
            botOwnerAdminId = if (botOwnerIdx >= 0 && !it.isNull(botOwnerIdx)) it.getString(botOwnerIdx) else null,
            senderDisplayName = if (senderDispIdx >= 0 && !it.isNull(senderDispIdx)) it.getString(senderDispIdx) else null,
            isAnnouncement = if (isAnnIdx >= 0 && !it.isNull(isAnnIdx)) it.getInt(isAnnIdx) == 1 else false,
            acknowledgedByCount = if (ackCountIdx >= 0 && !it.isNull(ackCountIdx)) it.getInt(ackCountIdx) else 0,
            hasAcknowledged = if (hasAckIdx >= 0 && !it.isNull(hasAckIdx)) it.getInt(hasAckIdx) == 1 else false,
            groupId = if (groupIdIdx >= 0 && !it.isNull(groupIdIdx)) it.getString(groupIdIdx) else null
        )
    }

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
            "timestamp ASC, rowid ASC"
        )
        cursor.use {
            while (it.moveToNext()) {
                list.add(cursorToMessage(it))
            }
        }
        list
    }

    /**
     * Loads the latest [limit] messages for [conversationId] in chronological (ASC) order.
     */
    suspend fun getRecentMessagesForConversation(
        conversationId: String,
        limit: Int
    ): List<Message> = withContext(ioDispatcher) {
        val safeLimit = limit.coerceAtLeast(1)
        val list = mutableListOf<Message>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT * FROM $TABLE_MESSAGES WHERE conversationId = ? ORDER BY timestamp DESC, rowid DESC LIMIT ?",
            arrayOf(conversationId, safeLimit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToMessage(cursor))
            }
        }
        list.asReversed()
    }

    suspend fun getMessagesPage(
        conversationId: String,
        limit: Int,
        offset: Int = 0
    ): List<Message> = withContext(ioDispatcher) {
        val safeLimit = limit.coerceAtLeast(1)
        val safeOffset = offset.coerceAtLeast(0)
        val list = mutableListOf<Message>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT * FROM $TABLE_MESSAGES WHERE conversationId = ? ORDER BY timestamp DESC, rowid DESC LIMIT ? OFFSET ?",
            arrayOf(conversationId, safeLimit.toString(), safeOffset.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToMessage(cursor))
            }
        }
        list.asReversed()
    }

    suspend fun getMessageCount(conversationId: String): Int = withContext(ioDispatcher) {
        val db = readableDatabase
        db.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_MESSAGES WHERE conversationId = ?",
            arrayOf(conversationId)
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    suspend fun getMessageById(messageId: String): Message? = withContext(ioDispatcher) {
        val db = readableDatabase
        db.query(
            TABLE_MESSAGES,
            null,
            "id = ?",
            arrayOf(messageId),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) cursorToMessage(cursor) else null
        }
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
            if (message.replyToMessageId != null) put("replyToMessageId", message.replyToMessageId) else putNull("replyToMessageId")
            if (message.replySenderName != null) put("replySenderName", message.replySenderName) else putNull("replySenderName")
            if (message.replyPreview != null) put("replyPreview", message.replyPreview) else putNull("replyPreview")
            if (message.replyType != null) put("replyType", message.replyType.name) else putNull("replyType")
            if (message.editedAt != null) put("editedAt", message.editedAt) else putNull("editedAt")
            put("isForwarded", if (message.isForwarded) 1 else 0)
            if (message.forwardedFromName != null) put("forwardedFromName", message.forwardedFromName) else putNull("forwardedFromName")
            put("isPinned", if (message.isPinned) 1 else 0)
            if (message.pinnedAt != null) put("pinnedAt", message.pinnedAt) else putNull("pinnedAt")
            put("senderType", message.senderType)
            if (message.botId != null) put("botId", message.botId) else putNull("botId")
            if (message.botOwnerAdminId != null) put("botOwnerAdminId", message.botOwnerAdminId) else putNull("botOwnerAdminId")
            if (message.senderDisplayName != null) put("senderDisplayName", message.senderDisplayName) else putNull("senderDisplayName")
            put("isAnnouncement", if (message.isAnnouncement) 1 else 0)
            put("acknowledgedByCount", message.acknowledgedByCount)
            put("hasAcknowledged", if (message.hasAcknowledged) 1 else 0)
            if (message.groupId != null) put("groupId", message.groupId) else putNull("groupId")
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

    suspend fun editMessageContent(
        messageId: String,
        expectedSenderId: String,
        newContent: String,
        editedAt: Long
    ): Message? = withContext(ioDispatcher) {
        val db = writableDatabase
        var updatedMsg: Message? = null
        db.beginTransaction()
        try {
            val existing = db.query(
                TABLE_MESSAGES,
                null,
                "id = ?",
                arrayOf(messageId),
                null,
                null,
                null,
                "1"
            ).use { if (it.moveToFirst()) cursorToMessage(it) else null }

            if (existing != null && existing.senderId == expectedSenderId && existing.type == MessageType.TEXT) {
                val values = ContentValues().apply {
                    put("content", newContent)
                    put("editedAt", editedAt)
                }
                val rows = db.update(TABLE_MESSAGES, values, "id = ? AND senderId = ?", arrayOf(messageId, expectedSenderId))
                if (rows > 0) {
                    updatedMsg = existing.copy(content = newContent, editedAt = editedAt)
                    refreshConversationSnippet(db, existing.conversationId)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (updatedMsg != null) {
            notifyChanged()
        }
        updatedMsg
    }

    suspend fun setMessagePinned(
        messageId: String,
        conversationId: String,
        pinned: Boolean,
        pinnedAt: Long? = if (pinned) System.currentTimeMillis() else null
    ): Boolean = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("isPinned", if (pinned) 1 else 0)
            if (pinned && pinnedAt != null) put("pinnedAt", pinnedAt) else putNull("pinnedAt")
        }
        val rows = db.update(
            TABLE_MESSAGES,
            values,
            "id = ? AND conversationId = ?",
            arrayOf(messageId, conversationId)
        )
        if (rows > 0) {
            notifyChanged()
            true
        } else {
            false
        }
    }

    // --- Message Reactions ---

    suspend fun getReactionsForConversation(conversationId: String): Map<String, List<MessageReaction>> = withContext(ioDispatcher) {
        val grouped = LinkedHashMap<String, MutableList<MessageReaction>>()
        val db = readableDatabase
        db.query(
            TABLE_MESSAGE_REACTIONS,
            null,
            "conversationId = ?",
            arrayOf(conversationId),
            null,
            null,
            "timestamp ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val reaction = MessageReaction(
                    messageId = cursor.getString(cursor.getColumnIndexOrThrow("messageId")),
                    conversationId = cursor.getString(cursor.getColumnIndexOrThrow("conversationId")),
                    reactorId = cursor.getString(cursor.getColumnIndexOrThrow("reactorId")),
                    reactorName = cursor.getString(cursor.getColumnIndexOrThrow("reactorName")),
                    emoji = cursor.getString(cursor.getColumnIndexOrThrow("emoji")),
                    timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp"))
                )
                grouped.getOrPut(reaction.messageId) { mutableListOf() }.add(reaction)
            }
        }
        grouped
    }

    suspend fun getReaction(messageId: String, reactorId: String): MessageReaction? = withContext(ioDispatcher) {
        val db = readableDatabase
        db.query(
            TABLE_MESSAGE_REACTIONS,
            null,
            "messageId = ? AND reactorId = ?",
            arrayOf(messageId, reactorId),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                MessageReaction(
                    messageId = cursor.getString(cursor.getColumnIndexOrThrow("messageId")),
                    conversationId = cursor.getString(cursor.getColumnIndexOrThrow("conversationId")),
                    reactorId = cursor.getString(cursor.getColumnIndexOrThrow("reactorId")),
                    reactorName = cursor.getString(cursor.getColumnIndexOrThrow("reactorName")),
                    emoji = cursor.getString(cursor.getColumnIndexOrThrow("emoji")),
                    timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp"))
                )
            } else {
                null
            }
        }
    }

    suspend fun upsertReaction(reaction: MessageReaction): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("messageId", reaction.messageId)
            put("conversationId", reaction.conversationId)
            put("reactorId", reaction.reactorId)
            put("reactorName", reaction.reactorName)
            put("emoji", reaction.emoji)
            put("timestamp", reaction.timestamp)
        }
        db.insertWithOnConflict(TABLE_MESSAGE_REACTIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    suspend fun removeReaction(messageId: String, reactorId: String): MessageReaction? = withContext(ioDispatcher) {
        val previous = getReaction(messageId, reactorId)
        val db = writableDatabase
        val rows = db.delete(TABLE_MESSAGE_REACTIONS, "messageId = ? AND reactorId = ?", arrayOf(messageId, reactorId))
        if (rows > 0) {
            notifyChanged()
        }
        previous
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
        db.delete(TABLE_MESSAGE_REACTIONS, "messageId = ?", arrayOf(messageId))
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
            db.delete(TABLE_MESSAGE_REACTIONS, "messageId = ?", arrayOf(targetMessageId))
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
            val isGroupIdx = it.getColumnIndex("isGroup")
            val groupIdIdx = it.getColumnIndex("groupId")
            val partCountIdx = it.getColumnIndex("participantCount")
            val callStatusIdx = it.getColumnIndex("callStatus")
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
                        durationSeconds = it.getInt(it.getColumnIndexOrThrow("durationSeconds")),
                        isGroup = if (isGroupIdx >= 0 && !it.isNull(isGroupIdx)) it.getInt(isGroupIdx) == 1 else false,
                        groupId = if (groupIdIdx >= 0 && !it.isNull(groupIdIdx)) it.getString(groupIdIdx) else null,
                        participantCount = if (partCountIdx >= 0 && !it.isNull(partCountIdx)) it.getInt(partCountIdx) else 1,
                        callStatus = if (callStatusIdx >= 0 && !it.isNull(callStatusIdx)) it.getString(callStatusIdx) else ""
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
            put("isGroup", if (record.isGroup) 1 else 0)
            if (record.groupId != null) put("groupId", record.groupId) else putNull("groupId")
            put("participantCount", record.participantCount)
            put("callStatus", record.callStatus)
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
                    list.add(cursorToMessage(cursor))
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
                results.add(cursorToMessage(it) to conv)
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

        val dbFile = context.getDatabasePath(dbName)
        val walFile = java.io.File("${dbFile.path}-wal")
        val sizeBytes = (if (dbFile.exists()) dbFile.length() else 0L) +
            (if (walFile.exists()) walFile.length() else 0L)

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
        db.execSQL("DELETE FROM $TABLE_MESSAGE_REACTIONS")
        db.execSQL("DELETE FROM $TABLE_MESSAGES")
        db.execSQL("DELETE FROM $TABLE_CONVERSATIONS")
        db.execSQL("DELETE FROM $TABLE_CALL_RECORDS")
        db.execSQL("DELETE FROM $TABLE_STATUSES")
        db.execSQL("DELETE FROM $TABLE_VAULT_FILES")
        db.execSQL("DELETE FROM $TABLE_INVITATIONS")
        db.execSQL("DELETE FROM $TABLE_INVITE_REDEMPTIONS")
        db.execSQL("DELETE FROM $TABLE_GROUP_PINNED_MESSAGES")
        db.execSQL("DELETE FROM $TABLE_LOCAL_GROUP_MEMBERS")
        db.execSQL("DELETE FROM $TABLE_LOCAL_GROUPS")
        db.execSQL("VACUUM")
        LocalMediaManager.clearAllLocalMedia(context)
        VaultCryptoManager.clearAllEncryptedFiles(context)
        notifyChanged()
    }

    suspend fun clearAccountData(): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.execSQL("DELETE FROM $TABLE_MESSAGE_REACTIONS")
        db.execSQL("DELETE FROM $TABLE_MESSAGES")
        db.execSQL("DELETE FROM $TABLE_CONVERSATIONS")
        db.execSQL("DELETE FROM $TABLE_CALL_RECORDS")
        db.execSQL("DELETE FROM $TABLE_STATUSES")
        db.execSQL("DELETE FROM $TABLE_VAULT_FILES")
        db.execSQL("DELETE FROM $TABLE_INVITATIONS")
        db.execSQL("DELETE FROM $TABLE_INVITE_REDEMPTIONS")
        db.execSQL("DELETE FROM $TABLE_GROUP_PINNED_MESSAGES")
        db.execSQL("DELETE FROM $TABLE_LOCAL_GROUP_MEMBERS")
        db.execSQL("DELETE FROM $TABLE_LOCAL_GROUPS")
        db.execSQL("DELETE FROM $TABLE_CONTACTS")
        db.execSQL("DELETE FROM $TABLE_USERS")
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

    // --- Groups & Group Members (Local Device Cache + Conversations) ---

    private fun ensureGroupConversationRowLocked(db: SQLiteDatabase, group: GroupInfo) {
        val convId = groupConversationId(group.groupId)
        var existingUnread = 0
        var existingPinned = 0
        var existingArchived = 0
        var existingLocked = 0
        var existingMuted = 0
        var existingLastMsg = ""
        var existingLastTs = 0L
        var existingStatus = MessageStatus.READ.name
        var exists = false

        db.query(
            TABLE_CONVERSATIONS,
            arrayOf(
                "unreadCount",
                "isPinned",
                "isArchived",
                "isLocked",
                "isMuted",
                "lastMessage",
                "lastMessageTimestamp",
                "lastMessageStatus"
            ),
            "id = ?",
            arrayOf(convId),
            null,
            null,
            null,
            "1"
        ).use { c ->
            if (c.moveToFirst()) {
                exists = true
                existingUnread = c.getInt(0)
                existingPinned = c.getInt(1)
                existingArchived = c.getInt(2)
                existingLocked = c.getInt(3)
                existingMuted = c.getInt(4)
                existingLastMsg = c.getString(5).orEmpty()
                existingLastTs = c.getLong(6)
                existingStatus = c.getString(7) ?: MessageStatus.READ.name
            }
        }

        val resolvedLastMsg = when {
            existingLastTs >= group.lastMessageAt && existingLastMsg.isNotBlank() -> existingLastMsg
            group.lastMessageText.isNotBlank() -> group.lastMessageText
            existingLastMsg.isNotBlank() -> existingLastMsg
            else -> "Group created"
        }
        val resolvedLastTs = maxOf(existingLastTs, group.lastMessageAt, group.updatedAt, group.createdAt)

        val values = ContentValues().apply {
            put("id", convId)
            put("contactId", convId)
            put("lastMessage", resolvedLastMsg)
            put("lastMessageTimestamp", resolvedLastTs)
            put("unreadCount", existingUnread)
            put("isPinned", existingPinned)
            put("isArchived", existingArchived)
            put("isLocked", existingLocked)
            put("isMuted", if (group.notificationPref == GroupNotificationPref.MUTED) 1 else if (exists) existingMuted else 0)
            put("lastMessageStatus", existingStatus)
            put("isGroup", 1)
            put("groupId", group.groupId)
            put("myGroupRole", group.myRole.name)
            put("memberCount", group.memberCount)
            put("botsEnabled", if (group.settings.botsEnabled) 1 else 0)
            put("groupCategory", group.category)
            put("groupDescription", group.description)
            put("notificationPref", group.notificationPref.name)
            put("pinnedMessageId", group.pinnedMessageId)
        }
        db.insertWithOnConflict(TABLE_CONVERSATIONS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun upsertGroupRowLocked(db: SQLiteDatabase, group: GroupInfo) {
        var existingDraft = ""
        db.query(
            TABLE_LOCAL_GROUPS,
            arrayOf("draftText"),
            "groupId = ?",
            arrayOf(group.groupId),
            null,
            null,
            null,
            "1"
        ).use { c ->
            if (c.moveToFirst()) existingDraft = c.getString(0).orEmpty()
        }

        val values = ContentValues().apply {
            put("groupId", group.groupId)
            put("name", group.name)
            put("description", group.description)
            put("category", group.category)
            put("avatarUrl", group.avatarUrl)
            put("ownerUid", group.ownerUid)
            put("memberCount", group.memberCount)
            put("botCount", group.botCount)
            put("botsEnabled", if (group.settings.botsEnabled) 1 else 0)
            put("requireJoinApproval", if (group.settings.requireJoinApproval) 1 else 0)
            put("whoCanSendMessages", group.settings.whoCanSendMessages.name)
            put("whoCanAddMembers", group.settings.whoCanAddMembers.name)
            put("whoCanEditInfo", group.settings.whoCanEditInfo.name)
            put("whoCanInvite", group.settings.whoCanInvite.name)
            put("whoCanPinAnnouncements", group.settings.whoCanPinAnnouncements.name)
            put("myRole", group.myRole.name)
            put("notificationPref", group.notificationPref.name)
            put("lastMessageText", group.lastMessageText)
            put("lastMessageAt", group.lastMessageAt)
            put("pinnedMessageId", group.pinnedMessageId)
            put("draftText", existingDraft)
            put("createdAt", group.createdAt)
            put("updatedAt", group.updatedAt)
        }
        db.insertWithOnConflict(TABLE_LOCAL_GROUPS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        ensureGroupConversationRowLocked(db, group)
    }

    suspend fun upsertLocalGroups(groups: List<GroupInfo>): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val activeIds = groups.map { it.groupId }.toSet()
            val existingGroups = mutableListOf<String>()
            db.query(TABLE_LOCAL_GROUPS, arrayOf("groupId"), null, null, null, null, null).use { c ->
                while (c.moveToNext()) {
                    existingGroups.add(c.getString(0))
                }
            }
            // Remove groups we are no longer part of
            for (oldGroupId in existingGroups) {
                if (oldGroupId !in activeIds) {
                    val convId = groupConversationId(oldGroupId)
                    db.delete(TABLE_GROUP_PINNED_MESSAGES, "groupId = ?", arrayOf(oldGroupId))
                    db.delete(TABLE_LOCAL_GROUP_MEMBERS, "groupId = ?", arrayOf(oldGroupId))
                    db.delete(TABLE_LOCAL_GROUPS, "groupId = ?", arrayOf(oldGroupId))
                    db.delete(TABLE_CONVERSATIONS, "id = ?", arrayOf(convId))
                }
            }
            for (group in groups) {
                upsertGroupRowLocked(db, group)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    suspend fun upsertLocalGroup(group: GroupInfo): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            upsertGroupRowLocked(db, group)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    suspend fun upsertLocalGroupDetails(details: GroupDetailsPayload): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val group = details.group.copy(
                myRole = details.myRole,
                notificationPref = details.notificationPref,
                memberCount = details.members.size.coerceAtLeast(details.group.memberCount),
                botCount = details.bots.size
            )
            upsertGroupRowLocked(db, group)

            db.delete(TABLE_LOCAL_GROUP_MEMBERS, "groupId = ?", arrayOf(group.groupId))
            for (member in details.members) {
                val mv = ContentValues().apply {
                    put("groupId", group.groupId)
                    put("uid", member.uid)
                    put("displayName", member.displayName)
                    put("username", member.username)
                    put("avatarSeed", member.avatarSeed)
                    put("role", member.role.name)
                    put("isBot", 0)
                    put("botType", "")
                    put("ownerAdminId", "")
                    put("joinedAt", member.joinedAt)
                }
                db.insertWithOnConflict(TABLE_LOCAL_GROUP_MEMBERS, null, mv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            for (bot in details.bots) {
                val bv = ContentValues().apply {
                    put("groupId", group.groupId)
                    put("uid", "bot:${bot.botId}")
                    put("displayName", bot.displayName)
                    put("username", bot.username)
                    put("avatarSeed", "bot_${bot.botId}")
                    put("role", "BOT")
                    put("isBot", 1)
                    put("botType", bot.botType.name)
                    put("ownerAdminId", bot.ownerAdminId)
                    put("joinedAt", bot.addedAt)
                }
                db.insertWithOnConflict(TABLE_LOCAL_GROUP_MEMBERS, null, bv, SQLiteDatabase.CONFLICT_REPLACE)
            }

            db.delete(TABLE_GROUP_PINNED_MESSAGES, "groupId = ?", arrayOf(group.groupId))
            for (pin in details.pinnedMessages) {
                val pv = ContentValues().apply {
                    put("groupId", group.groupId)
                    put("messageId", pin.messageId)
                    put("pinnedBy", pin.pinnedBy)
                    put("pinnedByName", pin.pinnedByName)
                    put("senderName", pin.senderName)
                    put("previewText", pin.previewText)
                    put("pinnedAt", pin.pinnedAt)
                }
                db.insertWithOnConflict(TABLE_GROUP_PINNED_MESSAGES, null, pv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    private fun cursorToGroupInfo(c: Cursor): GroupInfo {
        fun colStr(name: String, fallback: String = ""): String {
            val idx = c.getColumnIndex(name)
            return if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else fallback
        }
        fun colInt(name: String, fallback: Int = 0): Int {
            val idx = c.getColumnIndex(name)
            return if (idx >= 0 && !c.isNull(idx)) c.getInt(idx) else fallback
        }
        fun colLong(name: String, fallback: Long = 0L): Long {
            val idx = c.getColumnIndex(name)
            return if (idx >= 0 && !c.isNull(idx)) c.getLong(idx) else fallback
        }
        fun perm(name: String, default: GroupPermissionLevel): GroupPermissionLevel =
            runCatching { GroupPermissionLevel.valueOf(colStr(name, default.name)) }.getOrDefault(default)

        return GroupInfo(
            groupId = colStr("groupId"),
            name = colStr("name", "ZeroTrace Group"),
            description = colStr("description"),
            category = colStr("category", "GENERAL"),
            avatarUrl = colStr("avatarUrl"),
            ownerUid = colStr("ownerUid"),
            memberCount = colInt("memberCount", 1),
            botCount = colInt("botCount", 0),
            settings = GroupSettings(
                whoCanSendMessages = perm("whoCanSendMessages", GroupPermissionLevel.ALL_MEMBERS),
                whoCanAddMembers = perm("whoCanAddMembers", GroupPermissionLevel.ADMINS_ONLY),
                whoCanEditInfo = perm("whoCanEditInfo", GroupPermissionLevel.ADMINS_ONLY),
                whoCanInvite = perm("whoCanInvite", GroupPermissionLevel.ADMINS_ONLY),
                whoCanPinAnnouncements = perm("whoCanPinAnnouncements", GroupPermissionLevel.ADMINS_ONLY),
                botsEnabled = colInt("botsEnabled", 1) == 1,
                requireJoinApproval = colInt("requireJoinApproval", 0) == 1
            ),
            myRole = runCatching { GroupRole.valueOf(colStr("myRole", GroupRole.MEMBER.name)) }.getOrDefault(GroupRole.MEMBER),
            notificationPref = runCatching { GroupNotificationPref.valueOf(colStr("notificationPref", GroupNotificationPref.ALL.name)) }.getOrDefault(GroupNotificationPref.ALL),
            lastMessageText = colStr("lastMessageText"),
            lastMessageAt = colLong("lastMessageAt"),
            pinnedMessageId = colStr("pinnedMessageId"),
            createdAt = colLong("createdAt"),
            updatedAt = colLong("updatedAt")
        )
    }

    suspend fun getAllLocalGroups(): List<GroupInfo> = withContext(ioDispatcher) {
        val list = mutableListOf<GroupInfo>()
        readableDatabase.query(
            TABLE_LOCAL_GROUPS,
            null,
            null,
            null,
            null,
            null,
            "lastMessageAt DESC, updatedAt DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(cursorToGroupInfo(c))
            }
        }
        list
    }

    suspend fun getLocalGroupInfo(groupId: String): GroupInfo? = withContext(ioDispatcher) {
        readableDatabase.query(
            TABLE_LOCAL_GROUPS,
            null,
            "groupId = ?",
            arrayOf(groupId),
            null,
            null,
            null,
            "1"
        ).use { c ->
            if (c.moveToFirst()) cursorToGroupInfo(c) else null
        }
    }

    suspend fun getLocalGroupMembers(groupId: String): List<GroupMember> = withContext(ioDispatcher) {
        val list = mutableListOf<GroupMember>()
        readableDatabase.query(
            TABLE_LOCAL_GROUP_MEMBERS,
            null,
            "groupId = ? AND isBot = 0",
            arrayOf(groupId),
            null,
            null,
            "joinedAt ASC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    GroupMember(
                        uid = c.getString(c.getColumnIndexOrThrow("uid")),
                        displayName = c.getString(c.getColumnIndexOrThrow("displayName")),
                        username = c.getString(c.getColumnIndexOrThrow("username")).orEmpty(),
                        avatarSeed = c.getString(c.getColumnIndexOrThrow("avatarSeed")).orEmpty(),
                        role = runCatching {
                            GroupRole.valueOf(c.getString(c.getColumnIndexOrThrow("role")))
                        }.getOrDefault(GroupRole.MEMBER),
                        joinedAt = c.getLong(c.getColumnIndexOrThrow("joinedAt"))
                    )
                )
            }
        }
        list
    }

    suspend fun getLocalGroupBots(groupId: String): List<GroupBotMember> = withContext(ioDispatcher) {
        val list = mutableListOf<GroupBotMember>()
        readableDatabase.query(
            TABLE_LOCAL_GROUP_MEMBERS,
            null,
            "groupId = ? AND isBot = 1",
            arrayOf(groupId),
            null,
            null,
            "joinedAt ASC"
        ).use { c ->
            while (c.moveToNext()) {
                val rawUid = c.getString(c.getColumnIndexOrThrow("uid"))
                list.add(
                    GroupBotMember(
                        botId = rawUid.removePrefix("bot:"),
                        displayName = c.getString(c.getColumnIndexOrThrow("displayName")),
                        username = c.getString(c.getColumnIndexOrThrow("username")).orEmpty(),
                        botType = runCatching {
                            BotType.valueOf(c.getString(c.getColumnIndexOrThrow("botType")))
                        }.getOrDefault(BotType.MANUAL),
                        ownerAdminId = c.getString(c.getColumnIndexOrThrow("ownerAdminId")).orEmpty(),
                        addedAt = c.getLong(c.getColumnIndexOrThrow("joinedAt"))
                    )
                )
            }
        }
        list
    }

    suspend fun getLocalGroupPinnedMessages(groupId: String): List<GroupPinnedMessage> = withContext(ioDispatcher) {
        val list = mutableListOf<GroupPinnedMessage>()
        readableDatabase.query(
            TABLE_GROUP_PINNED_MESSAGES,
            null,
            "groupId = ?",
            arrayOf(groupId),
            null,
            null,
            "pinnedAt DESC"
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    GroupPinnedMessage(
                        messageId = c.getString(c.getColumnIndexOrThrow("messageId")),
                        groupId = c.getString(c.getColumnIndexOrThrow("groupId")),
                        pinnedBy = c.getString(c.getColumnIndexOrThrow("pinnedBy")).orEmpty(),
                        pinnedByName = c.getString(c.getColumnIndexOrThrow("pinnedByName")).orEmpty(),
                        senderName = c.getString(c.getColumnIndexOrThrow("senderName")).orEmpty(),
                        previewText = c.getString(c.getColumnIndexOrThrow("previewText")).orEmpty(),
                        pinnedAt = c.getLong(c.getColumnIndexOrThrow("pinnedAt"))
                    )
                )
            }
        }
        list
    }

    suspend fun updateLocalGroupNotificationPref(groupId: String, pref: GroupNotificationPref): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val convId = groupConversationId(groupId)
        db.update(
            TABLE_LOCAL_GROUPS,
            ContentValues().apply { put("notificationPref", pref.name) },
            "groupId = ?",
            arrayOf(groupId)
        )
        db.update(
            TABLE_CONVERSATIONS,
            ContentValues().apply {
                put("notificationPref", pref.name)
                put("isMuted", if (pref == GroupNotificationPref.MUTED) 1 else 0)
            },
            "id = ?",
            arrayOf(convId)
        )
        notifyChanged()
    }

    suspend fun saveGroupDraft(groupId: String, draft: String): Unit = withContext(ioDispatcher) {
        writableDatabase.update(
            TABLE_LOCAL_GROUPS,
            ContentValues().apply { put("draftText", draft) },
            "groupId = ?",
            arrayOf(groupId)
        )
    }

    suspend fun getGroupDraft(groupId: String): String = withContext(ioDispatcher) {
        readableDatabase.query(
            TABLE_LOCAL_GROUPS,
            arrayOf("draftText"),
            "groupId = ?",
            arrayOf(groupId),
            null,
            null,
            null,
            "1"
        ).use { c ->
            if (c.moveToFirst()) c.getString(0).orEmpty() else ""
        }
    }

    suspend fun deleteLocalGroup(groupId: String): Unit = withContext(ioDispatcher) {
        val db = writableDatabase
        val convId = groupConversationId(groupId)
        db.beginTransaction()
        try {
            db.delete(TABLE_MESSAGE_REACTIONS, "conversationId = ?", arrayOf(convId))
            db.delete(TABLE_MESSAGES, "conversationId = ?", arrayOf(convId))
            db.delete(TABLE_GROUP_PINNED_MESSAGES, "groupId = ?", arrayOf(groupId))
            db.delete(TABLE_LOCAL_GROUP_MEMBERS, "groupId = ?", arrayOf(groupId))
            db.delete(TABLE_LOCAL_GROUPS, "groupId = ?", arrayOf(groupId))
            db.delete(TABLE_CONVERSATIONS, "id = ?", arrayOf(convId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    suspend fun setAnnouncementAcknowledged(
        messageId: String,
        acknowledgedByCount: Int,
        hasAcknowledged: Boolean = true
    ): Unit = withContext(ioDispatcher) {
        val values = ContentValues().apply {
            put("acknowledgedByCount", acknowledgedByCount)
            put("hasAcknowledged", if (hasAcknowledged) 1 else 0)
        }
        val rows = writableDatabase.update(TABLE_MESSAGES, values, "id = ?", arrayOf(messageId))
        if (rows > 0) notifyChanged()
    }

    private fun groupConversationId(groupId: String): String =
        if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
}
