package com.connect.chat

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase as FrameworkSQLiteDatabase
import android.database.sqlite.SQLiteException
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.connect.chat.data.invite.InviteTokenUtils
import com.connect.chat.data.local.AndroidKeyStoreDatabaseKeyWrapper
import com.connect.chat.data.local.ConnectDatabase
import com.connect.chat.data.local.DatabaseKeyException
import com.connect.chat.data.local.DatabaseKeyManager
import com.connect.chat.data.local.DatabaseMigrationManager
import com.connect.chat.data.local.FileWrappedKeyStorage
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.MigrationTestHooks
import com.connect.chat.data.local.models.BotType
import com.connect.chat.data.local.models.CallDirection
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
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
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.VaultCategory
import com.connect.chat.data.local.models.VaultFileItem
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase as SqlCipherDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SqlCipherDatabaseMigrationTest {

    private lateinit var context: Context
    private lateinit var keysDir: File
    private lateinit var testKeyAlias: String
    private lateinit var keyManager: DatabaseKeyManager
    private val createdDbNames = mutableListOf<String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val suffix = UUID.randomUUID().toString().take(8)
        keysDir = File(context.noBackupFilesDir ?: context.filesDir, "test_sqlcipher_keys_$suffix")
        keysDir.mkdirs()
        testKeyAlias = "test_zerotrace_db_key_wrapper_$suffix"
        keyManager = DatabaseKeyManager(
            keyWrappingCipher = AndroidKeyStoreDatabaseKeyWrapper(keyAlias = testKeyAlias),
            wrappedKeyStorage = FileWrappedKeyStorage(keysDir)
        )
    }

    @After
    fun tearDown() {
        createdDbNames.forEach { dbName ->
            val dbFile = context.getDatabasePath(dbName)
            for (suffix in listOf("", "-wal", "-shm", "-journal", ".migrating", ".migrating-wal", ".migrating-shm", ".migrating.committed", ".bak", ".bak-wal", ".bak-shm")) {
                File("${dbFile.path}$suffix").delete()
            }
            context.deleteDatabase(dbName)
        }
        keysDir.deleteRecursively()
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(testKeyAlias)) ks.deleteEntry(testKeyAlias)
        }
    }

    private fun newDbName(): String =
        "test_sqlcipher_${UUID.randomUUID().toString().take(8)}.db".also { createdDbNames.add(it) }

    private fun newConnectDb(dbName: String): ConnectDatabase =
        ConnectDatabase(context, dbName = dbName, keyManager = keyManager)

    @Test
    fun newInstallation_createsEncryptedDatabaseWithoutPlaintextHeader() = runBlocking {
        val dbName = newDbName()
        val secretBody = "TOP_SECRET_NEW_INSTALL_MESSAGE_9911"
        val db = newConnectDb(dbName)
        try {
            val repo = LocalChatRepository(db)
            val contact = Contact(
                id = "peer_new_1",
                name = "Cipher Contact",
                phoneOrHandle = "@cipher1",
                isSaved = true
            )
            val convId = repo.startOrGetConversation(contact)
            repo.sendMessage(convId, contact.id, secretBody, MessageType.TEXT)
        } finally {
            db.close()
        }

        val dbFile = context.getDatabasePath(dbName)
        assertTrue(dbFile.exists())
        assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))

        val rawBytes = dbFile.readBytes()
        val rawText = String(rawBytes, StandardCharsets.ISO_8859_1)
        assertFalse(rawText.startsWith("SQLite format 3"))
        assertFalse(rawText.contains(secretBody))
        assertFalse(rawText.contains("Cipher Contact"))
    }

    @Test
    fun migrationFromPlaintextAllNineTables_preservesEveryRowIndexIntegrityAndRestart() = runBlocking {
        val dbName = newDbName()
        val dbFile = context.getDatabasePath(dbName)
        val token = InviteTokenUtils.generateSecureToken()
        createPlaintextV8Database(
            dbFile = dbFile,
            enableWal = true,
            messageCount = 12,
            inviteToken = token
        )
        assertTrue(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))

        // Open via ConnectDatabase -> triggers non-destructive migration
        val migratedDb = newConnectDb(dbName)
        try {
            val user = migratedDb.getCurrentUser()
            assertEquals("uid_legacy_user", user.id)
            assertEquals("Legacy Alice", user.name)

            val contacts = migratedDb.getAllContacts()
            assertEquals(2, contacts.size)

            val convs = migratedDb.getAllConversations()
            assertEquals(1, convs.size)
            assertEquals("conv_peer_1", convs[0].id)

            val messages = migratedDb.getMessagesForConversation("conv_peer_1")
            assertEquals(12, messages.size)
            assertEquals("Plaintext historical message #11", messages.last().content)

            val calls = migratedDb.getAllCallRecords()
            assertEquals(1, calls.size)
            assertEquals(321, calls[0].durationSeconds)

            val statuses = migratedDb.getActiveStatuses(now = 1_000L)
            assertEquals(1, statuses.size)
            assertEquals("Status from legacy DB", statuses[0].textContent)

            val vaultPath = File(context.filesDir, "zerotrace_vault_encrypted/dummy.ztvault")
            vaultPath.parentFile?.mkdirs()
            vaultPath.writeBytes(byteArrayOf(1, 2, 3, 4))
            try {
                val vaultFiles = migratedDb.getAllVaultFiles()
                assertEquals(1, vaultFiles.size)
                assertEquals("secret_passport.pdf", vaultFiles[0].originalName)
                assertEquals(VaultCategory.DOCUMENTS, vaultFiles[0].category)
                assertEquals("zerotrace_vault_master_key", vaultFiles[0].keyAlias)
            } finally {
                vaultPath.delete()
            }

            val invitations = migratedDb.getInvitationsForUser("uid_legacy_user")
            assertEquals(1, invitations.size)
            assertEquals(token, invitations[0].token)
            assertEquals("ZT-9988-ABCD", invitations[0].referralCode)

            val redemptions = migratedDb.getAllInviteRedemptions()
            assertEquals(1, redemptions.size)
            assertEquals("uid_accepter_1", redemptions[0].accepterUid)

            // Verify PRAGMA integrity_check and indexes on encrypted DB
            migratedDb.readableDatabase.rawQuery("PRAGMA integrity_check", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("ok", c.getString(0))
            }
            val indexes = mutableSetOf<String>()
            migratedDb.readableDatabase.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='index'",
                null
            ).use { c ->
                while (c.moveToNext()) indexes.add(c.getString(0))
            }
            assertTrue(indexes.contains("idx_messages_conversation"))
            assertTrue(indexes.contains("idx_vault_created"))
            assertTrue(indexes.contains("idx_invitations_created"))
        } finally {
            migratedDb.close()
        }

        // File on disk must now be encrypted (no SQLite header, no plaintext content)
        assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))
        assertFalse(File("${dbFile.path}.bak").exists())
        assertFalse(File("${dbFile.path}.migrating").exists())
        val rawDiskText = String(dbFile.readBytes(), StandardCharsets.ISO_8859_1)
        assertFalse(rawDiskText.contains("Plaintext historical message #11"))
        assertFalse(rawDiskText.contains("secret_passport.pdf"))

        // Simulate full application restart & perform repository operations
        val restartedDb = newConnectDb(dbName)
        try {
            val repo = LocalChatRepository(restartedDb)
            val sent = repo.sendMessage("conv_peer_1", "peer_1", "Post-migration encrypted msg", MessageType.TEXT)
            repo.updateMessagesStatus(listOf(sent.id), MessageStatus.DELIVERED)
            val searchHits = repo.searchMessages("Post-migration")
            assertEquals(1, searchHits.size)
            assertEquals("Post-migration encrypted msg", searchHits[0].first.content)

            val stats = restartedDb.getStorageStats()
            assertEquals(13, stats.totalMessagesOnDevice)
            assertTrue(stats.databaseSizeBytes > 0L)
        } finally {
            restartedDb.close()
        }
    }

    @Test
    fun migrationOfLargeMessageHistory_preservesAll1500Messages() = runBlocking {
        val dbName = newDbName()
        val dbFile = context.getDatabasePath(dbName)
        createPlaintextV8Database(
            dbFile = dbFile,
            enableWal = true,
            messageCount = 1500,
            inviteToken = InviteTokenUtils.generateSecureToken()
        )

        val db = newConnectDb(dbName)
        try {
            val messages = db.getMessagesForConversation("conv_peer_1")
            assertEquals(1500, messages.size)
            assertEquals("Plaintext historical message #0", messages.first().content)
            assertEquals("Plaintext historical message #1499", messages.last().content)

            val hits = db.searchMessages("historical message #1499")
            assertEquals(1, hits.size)
        } finally {
            db.close()
        }
        assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))
    }

    @Test
    fun corruptedMigrationDatabase_abortsSafelyAndPreservesOriginalPlaintextData() = runBlocking {
        val dbName = newDbName()
        val dbFile = context.getDatabasePath(dbName)
        createPlaintextV8Database(dbFile = dbFile, enableWal = false, messageCount = 5, inviteToken = "tok_corrupt")

        try {
            DatabaseMigrationManager.ensureEncryptedDatabaseReady(
                context = context,
                dbName = dbName,
                keyManager = keyManager,
                testHooks = MigrationTestHooks(
                    onAfterExportBeforeVerify = { migratingFile ->
                        // Corrupt the migrating file bytes before verification
                        val bytes = migratingFile.readBytes()
                        for (i in 100 until minOf(bytes.size, 300)) {
                            bytes[i] = (bytes[i].toInt() xor 0xAA).toByte()
                        }
                        migratingFile.writeBytes(bytes)
                    }
                )
            )
            fail("Expected migration verification failure for corrupted migrating DB")
        } catch (_: Throwable) {
            // Expected
        }

        // Original plaintext DB must still be completely intact and recoverable
        assertTrue(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))
        assertFalse(File("${dbFile.path}.bak").exists())

        // Clean retry succeeds with all 5 original messages intact
        val db = newConnectDb(dbName)
        try {
            assertEquals(5, db.getMessagesForConversation("conv_peer_1").size)
        } finally {
            db.close()
        }
    }

    @Test
    fun interruptedMigration_recoversSafelyFromPreCommitAndPostBackupStates() = runBlocking {
        // Scenario A: Crash after backup created and before migrating renamed into place (with valid commit marker)
        val dbNameA = newDbName()
        val dbFileA = context.getDatabasePath(dbNameA)
        createPlaintextV8Database(dbFileA, enableWal = false, messageCount = 4, inviteToken = "tok_int_a")
        try {
            DatabaseMigrationManager.ensureEncryptedDatabaseReady(
                context = context,
                dbName = dbNameA,
                keyManager = keyManager,
                testHooks = MigrationTestHooks(
                    onAfterBackupBeforePromote = { throw RuntimeException("Simulated process kill mid-swap") }
                )
            )
            fail("Expected simulated crash")
        } catch (_: RuntimeException) {
            // Expected
        }
        assertFalse(dbFileA.exists())
        assertTrue(File("${dbFileA.path}.bak").exists())
        assertTrue(File("${dbFileA.path}.migrating").exists())

        val recoveredA = newConnectDb(dbNameA)
        try {
            assertEquals(4, recoveredA.getMessagesForConversation("conv_peer_1").size)
        } finally {
            recoveredA.close()
        }
        assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFileA))

        // Scenario B: Crash after backup created, but migrating file was lost/corrupted -> rolls back to .bak and retries
        val dbNameB = newDbName()
        val dbFileB = context.getDatabasePath(dbNameB)
        createPlaintextV8Database(dbFileB, enableWal = false, messageCount = 6, inviteToken = "tok_int_b")
        try {
            DatabaseMigrationManager.ensureEncryptedDatabaseReady(
                context = context,
                dbName = dbNameB,
                keyManager = keyManager,
                testHooks = MigrationTestHooks(
                    onAfterBackupBeforePromote = {
                        File("${dbFileB.path}.migrating").delete()
                        throw RuntimeException("Simulated crash + missing migrating file")
                    }
                )
            )
            fail("Expected simulated crash")
        } catch (_: RuntimeException) {
            // Expected
        }
        val recoveredB = newConnectDb(dbNameB)
        try {
            assertEquals(6, recoveredB.getMessagesForConversation("conv_peer_1").size)
        } finally {
            recoveredB.close()
        }
        assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFileB))
    }

    @Test
    fun wrongEncryptionKey_failsToOpenWithoutDeletingOrCorruptingDatabase() = runBlocking {
        val dbName = newDbName()
        val db = newConnectDb(dbName)
        try {
            val repo = LocalChatRepository(db)
            val convId = repo.startOrGetConversation(
                Contact(id = "peer_k", name = "Key Test", phoneOrHandle = "@k", isSaved = true)
            )
            repo.sendMessage(convId, "peer_k", "Must remain unreadable to wrong key", MessageType.TEXT)
        } finally {
            db.close()
        }

        val dbFile = context.getDatabasePath(dbName)
        val wrongRaw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrongLiteral = keyManager.toSqlCipherRawKeyLiteral(wrongRaw)
        try {
            val badOpen = SqlCipherDatabase.openDatabase(
                dbFile.absolutePath,
                wrongLiteral,
                null,
                SqlCipherDatabase.OPEN_READWRITE,
                DatabaseMigrationManager.nonDestructiveErrorHandler,
                null
            )
            badOpen.close()
            fail("Expected SQLiteException when opening SQLCipher DB with wrong key")
        } catch (_: SQLiteException) {
            // Expected
        } finally {
            DatabaseKeyManager.zeroBytes(wrongRaw)
            DatabaseKeyManager.zeroBytes(wrongLiteral)
        }

        // Database still exists and opens intact with the real key
        val reopened = newConnectDb(dbName)
        try {
            val msgs = reopened.getMessagesForConversation("conv_peer_k")
            assertEquals(1, msgs.size)
            assertEquals("Must remain unreadable to wrong key", msgs[0].content)
        } finally {
            reopened.close()
        }
    }

    @Test
    fun missingKeystoreKeyOrMissingWrappedKey_failsClosedWithoutResettingDb() = runBlocking {
        val dbName = newDbName()
        val db = newConnectDb(dbName)
        try {
            val repo = LocalChatRepository(db)
            val convId = repo.startOrGetConversation(
                Contact(id = "peer_ks", name = "Keystore Guard", phoneOrHandle = "@ks", isSaved = true)
            )
            repo.sendMessage(convId, "peer_ks", "Protected payload", MessageType.TEXT)
        } finally {
            db.close()
        }

        val dbFile = context.getDatabasePath(dbName)
        val originalSize = dbFile.length()

        // 1. Delete wrapped key file -> opening encrypted DB must throw MissingWrappedKeyException, NOT recreate DB
        val storage = FileWrappedKeyStorage(keysDir)
        val backupWrappedBlob = storage.read(dbName)!!
        storage.delete(dbName)

        val missingKeyDb = newConnectDb(dbName)
        try {
            missingKeyDb.getAllContacts()
            fail("Expected MissingWrappedKeyException")
        } catch (_: DatabaseKeyException.MissingWrappedKeyException) {
            // Expected
        } finally {
            missingKeyDb.close()
        }
        assertTrue(dbFile.exists())
        assertEquals(originalSize, dbFile.length())
        assertFalse(storage.exists(dbName))

        // Restore wrapped key blob, then remove isolated test AndroidKeyStore alias
        storage.writeAtomic(dbName, backupWrappedBlob)
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        ks.deleteEntry(testKeyAlias)

        val missingMasterDb = newConnectDb(dbName)
        try {
            missingMasterDb.getAllContacts()
            fail("Expected MissingKeystoreMasterKeyException")
        } catch (_: DatabaseKeyException.MissingKeystoreMasterKeyException) {
            // Expected
        } finally {
            missingMasterDb.close()
        }
        assertTrue(dbFile.exists())
        assertEquals(originalSize, dbFile.length())
    }

    @Test
    fun encryptedV8DatabaseCopy_migratesNonDestructivelyToV9_preservingAllRecordsAndNewFeatures() = runBlocking {
        val dbName = newDbName()
        val dbFile = context.getDatabasePath(dbName)
        val initialToken = InviteTokenUtils.generateSecureToken()

        // 1. Seed v8 schema and encrypt into a v8 SQLCipher database
        createPlaintextV8Database(
            dbFile = dbFile,
            enableWal = true,
            messageCount = 25,
            inviteToken = initialToken
        )
        DatabaseMigrationManager.ensureEncryptedDatabaseReady(
            context = context,
            dbName = dbName,
            keyManager = keyManager
        )
        assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))

        // Snapshot an untouched copy of the encrypted v8 database before upgrading
        val v8UntouchedSnapshot = File(context.cacheDir, "v8_untouched_snapshot_${UUID.randomUUID().toString().take(6)}.db")
        dbFile.copyTo(v8UntouchedSnapshot, overwrite = true)

        try {
            // Confirm snapshot is indeed encrypted at SQLite user_version == 8
            val rawKey = keyManager.getExistingKey(dbName)
            val rawLiteral = keyManager.toSqlCipherRawKeyLiteral(rawKey)
            try {
                val snapDb = SqlCipherDatabase.openDatabase(
                    v8UntouchedSnapshot.absolutePath,
                    rawLiteral,
                    null,
                    SqlCipherDatabase.OPEN_READONLY,
                    DatabaseMigrationManager.nonDestructiveErrorHandler,
                    null
                )
                try {
                    assertEquals(8, snapDb.version)
                } finally {
                    snapDb.close()
                }
            } finally {
                DatabaseKeyManager.zeroBytes(rawKey)
                DatabaseKeyManager.zeroBytes(rawLiteral)
            }

            // 2. Open working copy through ConnectDatabase -> triggers non-destructive v8 -> v9 upgrade
            val upgradedDb = newConnectDb(dbName)
            val replyMsgId: String
            val editedMsgId: String
            try {
                assertEquals(ConnectDatabase.DATABASE_VERSION, upgradedDb.readableDatabase.version)
                assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))

                // Verify all existing records preserved intact
                assertEquals("uid_legacy_user", upgradedDb.getCurrentUser().id)
                val contacts = upgradedDb.getAllContacts()
                assertEquals(2, contacts.size)
                assertTrue(contacts.all { !it.isFavorite })
                assertEquals(25, upgradedDb.getMessagesForConversation("conv_peer_1").size)
                assertEquals(1, upgradedDb.getAllCallRecords().size)
                assertEquals(1, upgradedDb.getActiveStatuses(now = 1_000L).size)
                val vaultPath = File(context.filesDir, "zerotrace_vault_encrypted/dummy.ztvault")
                vaultPath.parentFile?.mkdirs()
                vaultPath.writeBytes(byteArrayOf(1, 2, 3, 4))
                try {
                    assertEquals(1, upgradedDb.getAllVaultFiles().size)
                } finally {
                    vaultPath.delete()
                }
                assertEquals(1, upgradedDb.getInvitationsForUser("uid_legacy_user").size)
                assertEquals(1, upgradedDb.getAllInviteRedemptions().size)

                // Verify new v9 capabilities via ConnectDatabase & LocalChatRepository
                val repo = LocalChatRepository(upgradedDb)

                // Favorites
                repo.setContactFavorite("peer_1", true)
                assertTrue(repo.getContact("peer_1")?.isFavorite == true)

                // Paginated loading over existing + new messages
                assertEquals(25, repo.getMessageCount("conv_peer_1"))
                val latestPage = upgradedDb.getRecentMessagesForConversation("conv_peer_1", limit = 10)
                assertEquals(10, latestPage.size)
                assertEquals("Plaintext historical message #15", latestPage.first().content)
                assertEquals("Plaintext historical message #24", latestPage.last().content)
                val olderPage = upgradedDb.getMessagesPage("conv_peer_1", limit = 10, offset = 10)
                assertEquals(10, olderPage.size)
                assertEquals("Plaintext historical message #5", olderPage.first().content)
                assertEquals("Plaintext historical message #14", olderPage.last().content)

                // Reply + Forward metadata
                val replyMsg = repo.sendMessage(
                    conversationId = "conv_peer_1",
                    recipientId = "peer_1",
                    content = "Replying to historical #24",
                    type = MessageType.TEXT,
                    replyToMessageId = "msg_24",
                    replySenderName = "Legacy Alice",
                    replyPreview = "Plaintext historical message #24",
                    replyType = MessageType.TEXT
                )
                replyMsgId = replyMsg.id

                val fwdMsg = repo.sendMessage(
                    conversationId = "conv_peer_1",
                    recipientId = "peer_1",
                    content = "Forwarded note",
                    type = MessageType.TEXT,
                    isForwarded = true,
                    forwardedFromName = "Bob Peer"
                )
                editedMsgId = fwdMsg.id
                val loadedFwd = upgradedDb.getMessageById(editedMsgId)!!
                assertTrue(loadedFwd.isForwarded)
                assertEquals("Bob Peer", loadedFwd.forwardedFromName)

                // Edit own message & reject editing peer message
                val edited = repo.editOwnMessage(editedMsgId, "Edited forwarded note")
                assertEquals("Edited forwarded note", edited?.content)
                assertNotNull(edited?.editedAt)
                assertEquals(null, repo.editOwnMessage("msg_1", "Should not edit peer msg"))

                // Multi-user reactions + single active reaction per user + delete cleanup
                repo.toggleOrSetOwnReaction(replyMsgId, "conv_peer_1", "👍")
                repo.applyRemoteReaction(replyMsgId, "conv_peer_1", "peer_1", "Bob Peer", "❤️", timestamp = 1001L)
                // Changing own reaction replaces previous reaction for same user
                repo.toggleOrSetOwnReaction(replyMsgId, "conv_peer_1", "👍") // toggle off
                repo.toggleOrSetOwnReaction(replyMsgId, "conv_peer_1", "🔥") // set new
                val reactions = upgradedDb.getReactionsForConversation("conv_peer_1")[replyMsgId].orEmpty()
                assertEquals(2, reactions.size)
                assertEquals("🔥", reactions.first { it.reactorId == "uid_legacy_user" }.emoji)
                assertEquals("❤️", reactions.first { it.reactorId == "peer_1" }.emoji)

                // Deleting message removes its reactions cleanly
                repo.deleteMessageForMe(replyMsgId, "conv_peer_1")
                assertTrue(upgradedDb.getReactionsForConversation("conv_peer_1")[replyMsgId].isNullOrEmpty())

                // Pin & unpin messages on encrypted upgraded DB
                assertTrue(repo.setMessagePinned(editedMsgId, "conv_peer_1", true))
                assertTrue(upgradedDb.getMessageById(editedMsgId)?.isPinned == true)
                assertNotNull(upgradedDb.getMessageById(editedMsgId)?.pinnedAt)
            } finally {
                upgradedDb.close()
            }

            // 3. Reopen migrated DB after simulated restart to ensure durability
            val reopened = newConnectDb(dbName)
            try {
                assertEquals(ConnectDatabase.DATABASE_VERSION, reopened.readableDatabase.version)
                assertTrue(reopened.getContact("peer_1")?.isFavorite == true)
                val persistedEdited = reopened.getMessageById(editedMsgId)!!
                assertEquals("Edited forwarded note", persistedEdited.content)
                assertNotNull(persistedEdited.editedAt)
                assertTrue(persistedEdited.isForwarded)
                assertTrue(persistedEdited.isPinned)
                assertNotNull(persistedEdited.pinnedAt)
                assertEquals(26, reopened.getMessageCount("conv_peer_1"))

                val repo2 = LocalChatRepository(reopened)
                assertTrue(repo2.setMessagePinned(editedMsgId, "conv_peer_1", false))
                assertFalse(reopened.getMessageById(editedMsgId)?.isPinned == true)
            } finally {
                reopened.close()
            }
        } finally {
            v8UntouchedSnapshot.delete()
        }
    }

    @Test
    fun messagePinAndReactionDeduplication_persistAcrossRestart() = runBlocking {
        val dbName = newDbName()
        val db1 = newConnectDb(dbName)
        val msgId: String
        val convId: String
        try {
            val repo = LocalChatRepository(db1)
            val peer = Contact(id = "peer_pin", name = "Pin Peer", phoneOrHandle = "@pinpeer", isSaved = true)
            convId = repo.startOrGetConversation(peer)
            val sent = repo.sendMessage(convId, peer.id, "Pin this note", MessageType.TEXT)
            msgId = sent.id

            // Single user reacts with ❤️ -> switches directly to 😂 -> removes 😂
            val first = repo.toggleOrSetOwnReaction(msgId, convId, "❤️")
            assertFalse(first.wasRemoved)
            assertEquals("❤️", first.applied?.emoji)

            val switched = repo.toggleOrSetOwnReaction(msgId, convId, "😂")
            assertFalse(switched.wasRemoved)
            assertEquals("😂", switched.applied?.emoji)
            val afterSwitch = db1.getReactionsForConversation(convId)[msgId].orEmpty()
            assertEquals(1, afterSwitch.size)
            assertEquals("😂", afterSwitch.first().emoji)

            val removed = repo.toggleOrSetOwnReaction(msgId, convId, "😂")
            assertTrue(removed.wasRemoved)
            assertTrue(db1.getReactionsForConversation(convId)[msgId].isNullOrEmpty())

            // Re-apply 👍 and pin message
            repo.toggleOrSetOwnReaction(msgId, convId, "👍")
            assertTrue(repo.setMessagePinned(msgId, convId, true))
        } finally {
            db1.close()
        }

        val db2 = newConnectDb(dbName)
        try {
            val persisted = db2.getMessageById(msgId)!!
            assertTrue(persisted.isPinned)
            assertNotNull(persisted.pinnedAt)
            val reactions = db2.getReactionsForConversation(convId)[msgId].orEmpty()
            assertEquals(1, reactions.size)
            assertEquals("👍", reactions.first().emoji)
        } finally {
            db2.close()
        }
    }

    @Test
    fun fullEncryptedCrud_messagesSendReceiveSearchDelete_contactsInvitesCallsVault() = runBlocking {
        val dbName = newDbName()
        val dbFile = context.getDatabasePath(dbName)
        val initialToken = InviteTokenUtils.generateSecureToken()
        createPlaintextV8Database(
            dbFile = dbFile,
            enableWal = true,
            messageCount = 3,
            inviteToken = initialToken
        )

        val vaultDir = File(context.filesDir, "zerotrace_vault_encrypted")
        vaultDir.mkdirs()
        val legacyVaultFile = File(vaultDir, "dummy.ztvault").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val addedVaultFile = File(vaultDir, "added_doc.ztvault").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }

        try {
            val db1 = newConnectDb(dbName)
            val sentMsgId: String
            val recvMsgId = "msg_incoming_cipher_${UUID.randomUUID().toString().take(8)}"
            val newToken = InviteTokenUtils.generateSecureToken()
            try {
                val repo = LocalChatRepository(db1)

                // 1. Messages: send, receive, mark read, search, delete
                val sent = repo.sendMessage("conv_peer_1", "peer_1", "Outbound secret alpha", MessageType.TEXT)
                sentMsgId = sent.id
                repo.receiveIncomingMessage(
                    Message(
                        id = recvMsgId,
                        conversationId = "conv_peer_1",
                        senderId = "peer_1",
                        receiverId = "uid_legacy_user",
                        content = "Inbound cipher beacon 42",
                        type = MessageType.TEXT,
                        status = MessageStatus.DELIVERED,
                        timestamp = System.currentTimeMillis()
                    )
                )

                val searchSent = repo.searchMessages("Outbound secret alpha")
                assertEquals(1, searchSent.size)
                val searchRecv = repo.searchMessages("Inbound cipher beacon 42")
                assertEquals(1, searchRecv.size)

                val readIds = repo.markIncomingMessagesReadAndGetIds("conv_peer_1", "peer_1")
                assertTrue(readIds.contains(recvMsgId))

                repo.deleteMessageForMe(sentMsgId, "conv_peer_1")
                assertTrue(repo.searchMessages("Outbound secret alpha").isEmpty())

                // 2. Contacts: add, query saved, delete
                val addedContact = repo.addContact(
                    name = "Diana Cipher",
                    phoneOrHandle = "@diana.c",
                    email = "diana@zerotrace.local",
                    isSaved = true
                )
                assertTrue(repo.getSavedContacts().any { it.id == addedContact.id && it.isSaved })
                repo.deleteContact("peer_2")
                assertEquals(null, repo.getContact("peer_2"))

                // 3. Invitations & redemptions
                val newInvite = InvitationRecord(
                    id = "inv_new_2",
                    token = newToken,
                    tokenHash = InviteTokenUtils.hashToken(newToken),
                    referralCode = "ZT-NEW2-9911",
                    referralCodeHash = "refhash2",
                    inviteUrl = "https://zerotrace.chat/invite?t=new2",
                    inviterUid = "uid_legacy_user",
                    inviterName = "Legacy Alice",
                    inviterAvatarSeed = "seed_a",
                    method = InviteMethod.QR,
                    maxUses = 3,
                    usedCount = 0,
                    createdAt = 50_000L,
                    expiresAt = 9_999_999_999_999L,
                    status = InviteStatus.ACTIVE
                )
                db1.upsertInvitation(newInvite)
                db1.updateInvitationUsage("inv_new_2", 1, 55_000L, InviteStatus.ACTIVE)
                db1.upsertInviteRedemption(
                    InviteRedemptionEvent(
                        id = "red_2",
                        inviteId = "inv_new_2",
                        accepterUid = addedContact.id,
                        accepterName = addedContact.name,
                        acceptedAt = 55_000L
                    )
                )
                db1.markInvitationRevoked("inv_1", 60_000L)

                // 4. Call history: record, verify, delete legacy call
                repo.recordCall(
                    contactId = addedContact.id,
                    contactName = addedContact.name,
                    contactAvatarSeed = addedContact.avatarSeed,
                    callType = CallType.AUDIO,
                    direction = CallDirection.INCOMING,
                    durationSeconds = 95
                )
                assertEquals(2, db1.getAllCallRecords().size)
                repo.deleteCallRecord("call_1")
                assertEquals(1, db1.getAllCallRecords().size)

                // 5. Vault metadata: add, verify, delete legacy item
                val addedVaultItem = VaultFileItem(
                    id = "vf_2",
                    originalName = "keys_backup.txt",
                    mimeType = "text/plain",
                    category = VaultCategory.DOCUMENTS,
                    encryptedPath = addedVaultFile.absolutePath,
                    sizeBytes = 512L,
                    encryptedSizeBytes = 540L,
                    createdAt = 70_000L,
                    keyAlias = "zerotrace_vault_master_key"
                )
                repo.saveVaultFile(addedVaultItem)
                val currentVault = db1.getAllVaultFiles()
                assertEquals(2, currentVault.size)
                val legacyItem = currentVault.first { it.id == "vf_1" }
                repo.deleteVaultFile(legacyItem)
                assertEquals(1, db1.getAllVaultFiles().size)
            } finally {
                db1.close()
            }

            // Confirm single encrypted DB file & no second plaintext DB
            assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))
            val relatedDbFiles = dbFile.parentFile?.listFiles { f ->
                f.name.startsWith(dbName) && !f.name.endsWith("-wal") && !f.name.endsWith("-shm")
            }?.map { it.name }.orEmpty()
            assertEquals(listOf(dbName), relatedDbFiles)

            // Restart DB & verify all changes persisted
            val db2 = newConnectDb(dbName)
            try {
                val repo2 = LocalChatRepository(db2)
                assertEquals(1, repo2.searchMessages("Inbound cipher beacon 42").size)
                assertTrue(repo2.searchMessages("Outbound secret alpha").isEmpty())
                assertTrue(repo2.getSavedContacts().any { it.name == "Diana Cipher" })
                assertEquals(null, repo2.getContact("peer_2"))

                val invites = db2.getInvitationsForUser("uid_legacy_user")
                assertEquals(InviteStatus.REVOKED, invites.first { it.id == "inv_1" }.status)
                assertEquals(1, invites.first { it.id == "inv_new_2" }.usedCount)
                assertEquals(2, db2.getAllInviteRedemptions().size)

                val calls = db2.getAllCallRecords()
                assertEquals(1, calls.size)
                assertEquals(95, calls[0].durationSeconds)

                val vaultFiles = db2.getAllVaultFiles()
                assertEquals(1, vaultFiles.size)
                assertEquals("keys_backup.txt", vaultFiles[0].originalName)
            } finally {
                db2.close()
            }
        } finally {
            legacyVaultFile.delete()
            addedVaultFile.delete()
        }
    }

    @Test
    fun encryptedDatabase_upgradesToV11_andPersistsGroupsBotsAndAnnouncementsAcrossRestart() = runBlocking {
        val dbName = newDbName()
        val dbFile = context.getDatabasePath(dbName)
        createPlaintextV8Database(
            dbFile = dbFile,
            enableWal = true,
            messageCount = 4,
            inviteToken = InviteTokenUtils.generateSecureToken()
        )

        val db1 = newConnectDb(dbName)
        try {
            assertTrue(db1.readableDatabase.version >= 11)
            val repo = LocalChatRepository(db1)

            val group = GroupInfo(
                groupId = "grp_v11_test",
                name = "Encrypted Ops Group",
                description = "V11 SQLCipher test group",
                category = "SECURITY",
                ownerUid = "uid_legacy_user",
                memberCount = 2,
                botCount = 1,
                settings = GroupSettings(
                    whoCanSendMessages = GroupPermissionLevel.ALL_MEMBERS,
                    whoCanAddMembers = GroupPermissionLevel.ADMINS_ONLY,
                    botsEnabled = true
                ),
                myRole = GroupRole.OWNER,
                notificationPref = GroupNotificationPref.MENTIONS_ONLY,
                lastMessageAt = 50_000L
            )
            val details = GroupDetailsPayload(
                group = group,
                myRole = GroupRole.OWNER,
                notificationPref = GroupNotificationPref.MENTIONS_ONLY,
                members = listOf(
                    GroupMember(uid = "uid_legacy_user", displayName = "Legacy Alice", role = GroupRole.OWNER),
                    GroupMember(uid = "peer_1", displayName = "Bob Peer", role = GroupRole.MEMBER)
                ),
                bots = listOf(
                    GroupBotMember(botId = "bot_1", displayName = "Sentinel Bot", username = "sentinel_bot", botType = BotType.AUTOMATIC)
                ),
                pinnedMessages = listOf(
                    GroupPinnedMessage(messageId = "msg_grp_1", groupId = "grp_v11_test", previewText = "System notice")
                )
            )
            repo.upsertLocalGroupDetails(details)

            val botAnnouncement = Message(
                id = "msg_grp_1",
                conversationId = "grp_v11_test",
                senderId = "bot_1",
                receiverId = "grp_v11_test",
                content = "System notice",
                type = MessageType.ANNOUNCEMENT,
                status = MessageStatus.DELIVERED,
                timestamp = 60_000L,
                senderType = "BOT",
                botId = "bot_1",
                botOwnerAdminId = "uid_legacy_user",
                senderDisplayName = "Sentinel Bot",
                isAnnouncement = true,
                acknowledgedByCount = 1,
                groupId = "grp_v11_test"
            )
            repo.syncGroupMessages("grp_v11_test", listOf(botAnnouncement))
            repo.setAnnouncementAcknowledged("msg_grp_1", 2, true)
        } finally {
            db1.close()
        }

        val db2 = newConnectDb(dbName)
        try {
            val repo2 = LocalChatRepository(db2)
            val loadedDetails = repo2.getLocalGroupDetails("grp_v11_test")
            assertNotNull(loadedDetails)
            assertEquals("Encrypted Ops Group", loadedDetails?.group?.name)
            assertEquals(GroupNotificationPref.MENTIONS_ONLY, loadedDetails?.notificationPref)
            assertEquals(2, loadedDetails?.members?.size)
            assertEquals(1, loadedDetails?.bots?.size)
            assertEquals("Sentinel Bot", loadedDetails?.bots?.first()?.displayName)
            assertEquals(1, loadedDetails?.pinnedMessages?.size)

            val msgs = db2.getMessagesForConversation("grp_v11_test")
            assertEquals(1, msgs.size)
            assertEquals("BOT", msgs[0].senderType)
            assertTrue(msgs[0].isAnnouncement)
            assertTrue(msgs[0].hasAcknowledged)
            assertEquals(2, msgs[0].acknowledgedByCount)
        } finally {
            db2.close()
        }
    }

    @Test
    fun encryptedDatabase_upgradesToV12_andPreservesOneToOneAndGroupCallRecordsAcrossRestart() = runBlocking {
        val dbName = newDbName()
        val dbFile = context.getDatabasePath(dbName)
        createPlaintextV8Database(
            dbFile = dbFile,
            enableWal = true,
            messageCount = 2,
            inviteToken = InviteTokenUtils.generateSecureToken()
        )

        val db1 = newConnectDb(dbName)
        try {
            assertEquals(12, db1.readableDatabase.version)
            assertFalse(DatabaseMigrationManager.isPlaintextSqliteHeader(dbFile))
            val repo = LocalChatRepository(db1)

            // Verify pre-existing 1:1 call record from v8 survives v12 schema upgrade
            val initialCalls = db1.getAllCallRecords()
            assertEquals(1, initialCalls.size)
            assertFalse(initialCalls[0].isGroup)
            assertEquals(321, initialCalls[0].durationSeconds)
            assertEquals(1, initialCalls[0].participantCount)

            // Verify new indexes created in v12
            val indexes = mutableSetOf<String>()
            db1.readableDatabase.rawQuery(
                "SELECT name FROM sqlite_master WHERE type='index'",
                null
            ).use { c ->
                while (c.moveToNext()) indexes.add(c.getString(0))
            }
            assertTrue(indexes.contains("idx_call_records_timestamp"))
            assertTrue(indexes.contains("idx_call_records_group"))

            // Insert a group call history record
            repo.recordGroupCall(
                callId = "gc_v12_test",
                groupId = "grp_ops",
                groupName = "Ops War Room",
                callType = CallType.VIDEO,
                direction = CallDirection.OUTGOING,
                durationSeconds = 485,
                participantCount = 7,
                callStatus = "ENDED"
            )
        } finally {
            db1.close()
        }

        val db2 = newConnectDb(dbName)
        try {
            assertEquals(12, db2.readableDatabase.version)
            val allCalls = db2.getAllCallRecords()
            assertEquals(2, allCalls.size)

            val groupCall = allCalls.first { it.isGroup }
            assertEquals("grp_ops", groupCall.groupId)
            assertEquals("Ops War Room", groupCall.contactName)
            assertEquals(CallType.VIDEO, groupCall.callType)
            assertEquals(485, groupCall.durationSeconds)
            assertEquals(7, groupCall.participantCount)
            assertEquals("ENDED", groupCall.callStatus)

            val oneToOneCall = allCalls.first { !it.isGroup }
            assertEquals("Bob Peer", oneToOneCall.contactName)
            assertEquals(321, oneToOneCall.durationSeconds)
        } finally {
            db2.close()
        }
    }

    private fun createPlaintextV8Database(
        dbFile: File,
        enableWal: Boolean,
        messageCount: Int,
        inviteToken: String
    ) {
        dbFile.parentFile?.mkdirs()
        val plain = FrameworkSQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            if (enableWal) {
                plain.enableWriteAheadLogging()
            }
            plain.version = 8
            plain.execSQL("CREATE TABLE users (id TEXT PRIMARY KEY, name TEXT NOT NULL, phoneOrHandle TEXT NOT NULL, email TEXT NOT NULL DEFAULT '', phoneNumber TEXT NOT NULL DEFAULT '', statusMessage TEXT NOT NULL, avatarSeed TEXT NOT NULL, isOnline INTEGER NOT NULL DEFAULT 1, discoverabilityVisibility TEXT NOT NULL DEFAULT 'NOBODY', searchableByUsername INTEGER NOT NULL DEFAULT 1, searchableByEmail INTEGER NOT NULL DEFAULT 0, searchableByPhone INTEGER NOT NULL DEFAULT 0, contactDiscoveryEnabled INTEGER NOT NULL DEFAULT 0)")
            plain.execSQL("CREATE TABLE contacts (id TEXT PRIMARY KEY, name TEXT NOT NULL, phoneOrHandle TEXT NOT NULL, email TEXT NOT NULL DEFAULT '', phoneNumber TEXT NOT NULL DEFAULT '', statusMessage TEXT NOT NULL, avatarSeed TEXT NOT NULL, lastSeen INTEGER NOT NULL, isOnline INTEGER NOT NULL DEFAULT 0, isSaved INTEGER NOT NULL DEFAULT 1, isBlocked INTEGER NOT NULL DEFAULT 0)")
            plain.execSQL("CREATE TABLE conversations (id TEXT PRIMARY KEY, contactId TEXT NOT NULL, lastMessage TEXT NOT NULL, lastMessageTimestamp INTEGER NOT NULL, unreadCount INTEGER NOT NULL DEFAULT 0, isPinned INTEGER NOT NULL DEFAULT 0, isArchived INTEGER NOT NULL DEFAULT 0, isLocked INTEGER NOT NULL DEFAULT 0, isMuted INTEGER NOT NULL DEFAULT 0, lastMessageStatus TEXT NOT NULL DEFAULT 'READ', FOREIGN KEY (contactId) REFERENCES contacts(id) ON DELETE CASCADE)")
            plain.execSQL("CREATE TABLE messages (id TEXT PRIMARY KEY, conversationId TEXT NOT NULL, senderId TEXT NOT NULL, receiverId TEXT NOT NULL, content TEXT NOT NULL, type TEXT NOT NULL DEFAULT 'TEXT', status TEXT NOT NULL DEFAULT 'SENT', timestamp INTEGER NOT NULL, mediaDurationSeconds INTEGER, mediaLocalPath TEXT, mediaFileName TEXT, mediaMimeType TEXT, mediaSizeBytes INTEGER, isDeviceOnly INTEGER NOT NULL DEFAULT 1, FOREIGN KEY (conversationId) REFERENCES conversations(id) ON DELETE CASCADE)")
            plain.execSQL("CREATE TABLE call_records (id TEXT PRIMARY KEY, contactId TEXT NOT NULL, contactName TEXT NOT NULL, contactAvatarSeed TEXT NOT NULL, callType TEXT NOT NULL, direction TEXT NOT NULL, timestamp INTEGER NOT NULL, durationSeconds INTEGER NOT NULL DEFAULT 0)")
            plain.execSQL("CREATE TABLE statuses (id TEXT PRIMARY KEY, ownerId TEXT NOT NULL, ownerName TEXT NOT NULL, ownerHandle TEXT NOT NULL DEFAULT '', ownerAvatarSeed TEXT NOT NULL, mediaType TEXT NOT NULL DEFAULT 'TEXT', textContent TEXT NOT NULL DEFAULT '', caption TEXT NOT NULL DEFAULT '', backgroundColorHex TEXT NOT NULL DEFAULT '#00897B', mediaLocalPath TEXT, mediaMimeType TEXT, mediaSizeBytes INTEGER, mediaDurationSeconds INTEGER, timestamp INTEGER NOT NULL, expiresAt INTEGER NOT NULL, isViewed INTEGER NOT NULL DEFAULT 0)")
            plain.execSQL("CREATE TABLE vault_files (id TEXT PRIMARY KEY, originalName TEXT NOT NULL, mimeType TEXT NOT NULL, category TEXT NOT NULL, encryptedPath TEXT NOT NULL, sizeBytes INTEGER NOT NULL, encryptedSizeBytes INTEGER NOT NULL, createdAt INTEGER NOT NULL, keyAlias TEXT NOT NULL)")
            plain.execSQL("CREATE TABLE invitations (id TEXT PRIMARY KEY, token TEXT NOT NULL, tokenHash TEXT NOT NULL, referralCode TEXT NOT NULL, referralCodeHash TEXT NOT NULL, inviteUrl TEXT NOT NULL, inviterUid TEXT NOT NULL, inviterName TEXT NOT NULL, inviterAvatarSeed TEXT NOT NULL, method TEXT NOT NULL, recipientHint TEXT NOT NULL DEFAULT '', recipientKeyHash TEXT NOT NULL DEFAULT '', maxUses INTEGER NOT NULL DEFAULT 5, usedCount INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL, expiresAt INTEGER NOT NULL, revokedAt INTEGER, lastUsedAt INTEGER, status TEXT NOT NULL DEFAULT 'ACTIVE')")
            plain.execSQL("CREATE TABLE invite_redemptions (id TEXT PRIMARY KEY, inviteId TEXT NOT NULL, accepterUid TEXT NOT NULL, accepterName TEXT NOT NULL, acceptedAt INTEGER NOT NULL)")

            plain.execSQL("CREATE INDEX idx_messages_conversation ON messages (conversationId, timestamp)")
            plain.execSQL("CREATE INDEX idx_conversations_timestamp ON conversations (lastMessageTimestamp DESC)")
            plain.execSQL("CREATE INDEX idx_statuses_expires ON statuses (expiresAt, timestamp DESC)")
            plain.execSQL("CREATE INDEX idx_vault_created ON vault_files (createdAt DESC)")
            plain.execSQL("CREATE INDEX idx_invitations_created ON invitations (inviterUid, createdAt DESC)")
            plain.execSQL("CREATE INDEX idx_invite_redemptions ON invite_redemptions (inviteId, acceptedAt DESC)")

            plain.execSQL("INSERT INTO users (id, name, phoneOrHandle, email, statusMessage, avatarSeed) VALUES ('uid_legacy_user', 'Legacy Alice', '@alice', 'alice@example.com', 'Legacy bio', 'seed_a')")
            plain.execSQL("INSERT INTO contacts (id, name, phoneOrHandle, statusMessage, avatarSeed, lastSeen, isSaved) VALUES ('peer_1', 'Bob Peer', '@bob', 'Hi', 'seed_b', 1000, 1)")
            plain.execSQL("INSERT INTO contacts (id, name, phoneOrHandle, statusMessage, avatarSeed, lastSeen, isSaved) VALUES ('peer_2', 'Carol Peer', '@carol', 'Bio', 'seed_c', 2000, 1)")
            plain.execSQL("INSERT INTO conversations (id, contactId, lastMessage, lastMessageTimestamp, unreadCount) VALUES ('conv_peer_1', 'peer_1', 'Plaintext historical message #${messageCount - 1}', 50000, 1)")

            plain.beginTransaction()
            try {
                for (i in 0 until messageCount) {
                    val cv = ContentValues().apply {
                        put("id", "msg_$i")
                        put("conversationId", "conv_peer_1")
                        put("senderId", if (i % 2 == 0) "uid_legacy_user" else "peer_1")
                        put("receiverId", if (i % 2 == 0) "peer_1" else "uid_legacy_user")
                        put("content", "Plaintext historical message #$i")
                        put("type", MessageType.TEXT.name)
                        put("status", MessageStatus.READ.name)
                        put("timestamp", 10_000L + i)
                        put("isDeviceOnly", 1)
                    }
                    plain.insertOrThrow("messages", null, cv)
                }
                plain.setTransactionSuccessful()
            } finally {
                plain.endTransaction()
            }

            plain.execSQL("INSERT INTO call_records (id, contactId, contactName, contactAvatarSeed, callType, direction, timestamp, durationSeconds) VALUES ('call_1', 'peer_1', 'Bob Peer', 'seed_b', '${CallType.VIDEO.name}', '${CallDirection.OUTGOING.name}', 20000, 321)")
            plain.execSQL("INSERT INTO statuses (id, ownerId, ownerName, ownerHandle, ownerAvatarSeed, mediaType, textContent, timestamp, expiresAt) VALUES ('st_1', 'peer_1', 'Bob Peer', '@bob', 'seed_b', '${StatusMediaType.TEXT.name}', 'Status from legacy DB', 500, 9999999999999)")

            val vaultPath = File(context.filesDir, "zerotrace_vault_encrypted/dummy.ztvault").absolutePath
            plain.execSQL("INSERT INTO vault_files (id, originalName, mimeType, category, encryptedPath, sizeBytes, encryptedSizeBytes, createdAt, keyAlias) VALUES ('vf_1', 'secret_passport.pdf', 'application/pdf', '${VaultCategory.DOCUMENTS.name}', '$vaultPath', 4096, 4128, 30000, 'zerotrace_vault_master_key')")

            plain.execSQL(
                "INSERT INTO invitations (id, token, tokenHash, referralCode, referralCodeHash, inviteUrl, inviterUid, inviterName, inviterAvatarSeed, method, recipientHint, recipientKeyHash, maxUses, usedCount, createdAt, expiresAt, status) VALUES ('inv_1', ?, ?, 'ZT-9988-ABCD', 'refhash', 'https://zerotrace.chat/invite?t=x', 'uid_legacy_user', 'Legacy Alice', 'seed_a', '${InviteMethod.LINK.name}', 'Bob', 'rh', 5, 1, 1000, 9999999999999, '${InviteStatus.ACTIVE.name}')",
                arrayOf(inviteToken, InviteTokenUtils.hashToken(inviteToken))
            )
            plain.execSQL("INSERT INTO invite_redemptions (id, inviteId, accepterUid, accepterName, acceptedAt) VALUES ('red_1', 'inv_1', 'uid_accepter_1', 'Accepter One', 40000)")
        } finally {
            plain.close()
        }
    }
}
