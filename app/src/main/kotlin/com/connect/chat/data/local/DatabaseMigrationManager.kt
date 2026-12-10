package com.connect.chat.data.local

import android.content.Context
import android.database.Cursor
import android.util.Log
import net.zetetic.database.DatabaseErrorHandler
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

internal object SqlCipherLoader {
    @Volatile
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (!loaded) {
                System.loadLibrary("sqlcipher")
                loaded = true
            }
        }
    }
}

internal class NonDestructiveDatabaseErrorHandler : DatabaseErrorHandler {
    override fun onCorruption(dbObj: SQLiteDatabase, exception: android.database.sqlite.SQLiteException) {
        // Strictly preserve database files; never silently delete user data on corruption or wrong key.
        Log.e(TAG, "SQLCipher reported database error on ${dbObj.path}: ${exception.message}")
    }

    companion object {
        private const val TAG = "ZeroTraceDbError"
    }
}

internal class MigrationVerificationException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause)

internal data class MigrationTestHooks(
    val onAfterExportBeforeVerify: ((migratingFile: File) -> Unit)? = null,
    val onBeforeCommitMarker: (() -> Unit)? = null,
    val onAfterCommitMarkerBeforeBackup: (() -> Unit)? = null,
    val onAfterBackupBeforePromote: (() -> Unit)? = null,
    val onAfterPromoteBeforeVerify: (() -> Unit)? = null
)

object DatabaseMigrationManager {
    private const val TAG = "DatabaseMigrationMgr"
    private val SQLITE_PLAINTEXT_HEADER = "SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII)
    private val dbLocks = ConcurrentHashMap<String, Any>()
    internal val nonDestructiveErrorHandler: DatabaseErrorHandler = NonDestructiveDatabaseErrorHandler()

    private data class TableSnapshot(
        val name: String,
        val rowCount: Long,
        val firstRowSignature: String?,
        val lastRowSignature: String?
    )

    private data class PlaintextSnapshot(
        val version: Int,
        val schemaObjects: Set<Pair<String, String>>,
        val tables: List<TableSnapshot>
    )

    fun isPlaintextSqliteHeader(file: File): Boolean {
        if (!file.exists() || file.length() < SQLITE_PLAINTEXT_HEADER.size) {
            return false
        }
        return runCatching {
            val header = ByteArray(SQLITE_PLAINTEXT_HEADER.size)
            FileInputStream(file).use { fis ->
                var offset = 0
                while (offset < header.size) {
                    val read = fis.read(header, offset, header.size - offset)
                    if (read <= 0) break
                    offset += read
                }
                offset == header.size && header.contentEquals(SQLITE_PLAINTEXT_HEADER)
            }
        }.getOrDefault(false)
    }

    internal fun ensureEncryptedDatabaseReady(
        context: Context,
        dbName: String,
        keyManager: DatabaseKeyManager,
        testHooks: MigrationTestHooks? = null
    ): ByteArray {
        SqlCipherLoader.ensureLoaded()
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.let { parent ->
            if (!parent.exists()) {
                parent.mkdirs()
            }
        }
        val lockKey = runCatching { dbFile.canonicalPath }.getOrDefault(dbFile.absolutePath)
        val lock = dbLocks.computeIfAbsent(lockKey) { Any() }

        return synchronized(lock) {
            recoverInterruptedMigration(dbFile, dbName, keyManager)

            if (!dbFile.exists()) {
                deleteDbWithSidecars(migratingFileFor(dbFile))
                val rawKey = keyManager.getOrCreateKey(dbName, allowCreate = true)
                return@synchronized try {
                    keyManager.toSqlCipherRawKeyLiteral(rawKey)
                } finally {
                    DatabaseKeyManager.zeroBytes(rawKey)
                }
            }

            if (dbFile.length() == 0L) {
                if (keyManager.hasStoredKey(dbName)) {
                    throw MigrationVerificationException(
                        "Existing database file $dbName is 0 bytes while a stored key exists; refusing to overwrite."
                    )
                }
                // Empty stub left prior to initial schema creation; safe to remove only when no key exists.
                deleteDbWithSidecars(dbFile)
                val rawKey = keyManager.getOrCreateKey(dbName, allowCreate = true)
                return@synchronized try {
                    keyManager.toSqlCipherRawKeyLiteral(rawKey)
                } finally {
                    DatabaseKeyManager.zeroBytes(rawKey)
                }
            }

            if (isPlaintextSqliteHeader(dbFile)) {
                return@synchronized migratePlaintextToSqlCipher(
                    dbFile = dbFile,
                    dbName = dbName,
                    keyManager = keyManager,
                    testHooks = testHooks
                )
            }

            // Already encrypted (or non-plaintext) DB: strictly forbid generating a replacement key.
            val existingKey = keyManager.getExistingKey(dbName)
            try {
                keyManager.toSqlCipherRawKeyLiteral(existingKey)
            } finally {
                DatabaseKeyManager.zeroBytes(existingKey)
            }
        }
    }

    private fun recoverInterruptedMigration(
        dbFile: File,
        dbName: String,
        keyManager: DatabaseKeyManager
    ) {
        val migratingFile = migratingFileFor(dbFile)
        val backupFile = backupFileFor(dbFile)
        val commitMarker = commitMarkerFor(dbFile)

        if (backupFile.exists()) {
            if (dbFile.exists()) {
                val dbVerified = commitMarker.exists() &&
                    !isPlaintextSqliteHeader(dbFile) &&
                    verifyFileOpensWithStoredKey(dbFile, dbName, keyManager)
                if (dbVerified) {
                    // Atomic swap already succeeded before interruption; remove leftover backup & staging files.
                    deleteDbWithSidecars(backupFile)
                    deleteDbWithSidecars(migratingFile)
                    commitMarker.delete()
                } else {
                    // Swap did not finish cleanly; restore backup without losing original data.
                    deleteDbWithSidecars(dbFile)
                    restoreSidecarsAndMain(from = backupFile, to = dbFile)
                    deleteDbWithSidecars(migratingFile)
                    commitMarker.delete()
                }
            } else {
                // Process stopped after moving original -> .bak and before moving .migrating -> original.
                val canCompleteForward = commitMarker.exists() &&
                    migratingFile.exists() &&
                    !isPlaintextSqliteHeader(migratingFile) &&
                    verifyFileOpensWithStoredKey(migratingFile, dbName, keyManager)
                if (canCompleteForward) {
                    if (!migratingFile.renameTo(dbFile) || !verifyFileOpensWithStoredKey(dbFile, dbName, keyManager)) {
                        deleteDbWithSidecars(dbFile)
                        restoreSidecarsAndMain(from = backupFile, to = dbFile)
                        deleteDbWithSidecars(migratingFile)
                        commitMarker.delete()
                        return
                    }
                    deleteDbWithSidecars(backupFile)
                    deleteDbWithSidecars(migratingFile)
                    commitMarker.delete()
                } else {
                    restoreSidecarsAndMain(from = backupFile, to = dbFile)
                    deleteDbWithSidecars(migratingFile)
                    commitMarker.delete()
                }
            }
            return
        }

        if (commitMarker.exists()) {
            commitMarker.delete()
        }
        if (migratingFile.exists()) {
            deleteDbWithSidecars(migratingFile)
        }
    }

    private fun verifyFileOpensWithStoredKey(
        file: File,
        dbName: String,
        keyManager: DatabaseKeyManager
    ): Boolean {
        if (!file.exists() || file.length() == 0L || !keyManager.hasStoredKey(dbName)) {
            return false
        }
        var rawKey: ByteArray? = null
        var keyLiteral: ByteArray? = null
        return try {
            rawKey = keyManager.getExistingKey(dbName)
            keyLiteral = keyManager.toSqlCipherRawKeyLiteral(rawKey)
            val db = SQLiteDatabase.openDatabase(
                file.absolutePath,
                keyLiteral,
                null,
                SQLiteDatabase.OPEN_READONLY,
                nonDestructiveErrorHandler,
                null
            )
            try {
                verifyIntegrityOk(db)
                true
            } finally {
                db.close()
            }
        } catch (_: Throwable) {
            false
        } finally {
            DatabaseKeyManager.zeroBytes(rawKey)
            DatabaseKeyManager.zeroBytes(keyLiteral)
        }
    }

    private fun migratePlaintextToSqlCipher(
        dbFile: File,
        dbName: String,
        keyManager: DatabaseKeyManager,
        testHooks: MigrationTestHooks?
    ): ByteArray {
        val migratingFile = migratingFileFor(dbFile)
        val backupFile = backupFileFor(dbFile)
        val commitMarker = commitMarkerFor(dbFile)

        // 1. Checkpoint & close any plaintext WAL state, and capture schema + row snapshot.
        val snapshot = checkpointAndSnapshotPlaintext(dbFile)

        // 2. Clean any stale staging artifacts from an earlier aborted export.
        deleteDbWithSidecars(migratingFile)
        if (commitMarker.exists()) commitMarker.delete()

        // 3. Provision or load the 256-bit DB key wrapped by Android Keystore, verifying unwrap.
        val rawKey = keyManager.getOrCreateKey(dbName, allowCreate = true)
        var exportLiteral: ByteArray? = null
        var verifyRawKey: ByteArray? = null
        var verifyLiteral: ByteArray? = null
        var finalLiteral: ByteArray? = null

        try {
            exportLiteral = keyManager.toSqlCipherRawKeyLiteral(rawKey)

            // 4. Create the separate encrypted migration DB and export all schema objects & rows.
            val migratingDb = SQLiteDatabase.openDatabase(
                migratingFile.absolutePath,
                exportLiteral,
                null,
                SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.OPEN_READWRITE,
                nonDestructiveErrorHandler,
                null
            )
            try {
                val escapedPlainPath = dbFile.absolutePath.replace("'", "''")
                migratingDb.execSQL("ATTACH DATABASE '$escapedPlainPath' AS plaintext KEY ''")
                try {
                    migratingDb.rawQuery("SELECT sqlcipher_export('main', 'plaintext')", null).use { cursor ->
                        cursor.moveToFirst()
                    }
                } finally {
                    runCatching { migratingDb.execSQL("DETACH DATABASE plaintext") }
                }
                migratingDb.version = snapshot.version
                if (!verifyIntegrityOk(migratingDb)) {
                    throw MigrationVerificationException("PRAGMA integrity_check failed immediately after sqlcipher_export")
                }
            } finally {
                migratingDb.close()
            }

            testHooks?.onAfterExportBeforeVerify?.invoke(migratingFile)

            // 5. Verify encrypted file header + re-open with stored key + verify schema, counts & rows.
            if (!migratingFile.exists() || migratingFile.length() == 0L) {
                throw MigrationVerificationException("Migrated encrypted database file is missing or empty")
            }
            if (isPlaintextSqliteHeader(migratingFile)) {
                throw MigrationVerificationException("Migrated database still exposes SQLite plaintext header")
            }

            verifyRawKey = keyManager.getExistingKey(dbName)
            verifyLiteral = keyManager.toSqlCipherRawKeyLiteral(verifyRawKey)
            verifyMigratedDatabase(migratingFile, verifyLiteral, snapshot)

            // 6. Atomic replacement with recoverable rollback.
            testHooks?.onBeforeCommitMarker?.invoke()
            commitMarker.writeText("committed:${System.currentTimeMillis()}", StandardCharsets.UTF_8)
            testHooks?.onAfterCommitMarkerBeforeBackup?.invoke()

            moveDbAndSidecars(from = dbFile, to = backupFile)
            testHooks?.onAfterBackupBeforePromote?.invoke()

            if (!migratingFile.renameTo(dbFile)) {
                restoreSidecarsAndMain(from = backupFile, to = dbFile)
                commitMarker.delete()
                throw IOException("Failed to rename migrated encrypted database into place")
            }
            // Clear any migrating sidecar files if SQLCipher created any during export.
            deleteSidecarsOnly(migratingFile)
            testHooks?.onAfterPromoteBeforeVerify?.invoke()

            // 7. Confirm final target opens cleanly with stored key before discarding original backup.
            finalLiteral = keyManager.toSqlCipherRawKeyLiteral(verifyRawKey)
            val confirmed = verifyFinalDatabaseOpens(dbFile, finalLiteral, snapshot.version)
            if (!confirmed) {
                deleteDbWithSidecars(dbFile)
                restoreSidecarsAndMain(from = backupFile, to = dbFile)
                commitMarker.delete()
                throw MigrationVerificationException("Post-swap verification failed; restored original plaintext database")
            }

            deleteDbWithSidecars(backupFile)
            commitMarker.delete()
            Log.i(TAG, "Successfully migrated $dbName to encrypted SQLCipher (${snapshot.tables.size} tables)")

            val result = finalLiteral
            finalLiteral = null
            return result
        } catch (t: Throwable) {
            DatabaseKeyManager.zeroBytes(finalLiteral)
            // Preserve original plaintext database on any pre-swap failure.
            if (!backupFile.exists() && migratingFile.exists()) {
                deleteDbWithSidecars(migratingFile)
            }
            if (commitMarker.exists() && !backupFile.exists()) {
                commitMarker.delete()
            }
            throw t
        } finally {
            DatabaseKeyManager.zeroBytes(rawKey)
            DatabaseKeyManager.zeroBytes(exportLiteral)
            DatabaseKeyManager.zeroBytes(verifyRawKey)
            DatabaseKeyManager.zeroBytes(verifyLiteral)
        }
    }

    private fun checkpointAndSnapshotPlaintext(dbFile: File): PlaintextSnapshot {
        val plainDb = android.database.sqlite.SQLiteDatabase.openDatabase(
            dbFile.absolutePath,
            null,
            android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
        )
        return try {
            // Flush any WAL pages into main DB and switch to DELETE mode so -wal/-shm are cleanly closed/removed.
            plainDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            plainDb.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }

            val version = plainDb.version
            val schemaObjects = LinkedHashSet<Pair<String, String>>()
            val tableNames = mutableListOf<String>()

            plainDb.rawQuery(
                "SELECT type, name FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_metadata' ORDER BY type, name",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val type = cursor.getString(0)
                    val name = cursor.getString(1)
                    schemaObjects.add(type to name)
                    if (type == "table") {
                        tableNames.add(name)
                    }
                }
            }

            val tableSnapshots = tableNames.map { table ->
                val quoted = quoteIdent(table)
                val count = plainDb.rawQuery("SELECT COUNT(*) FROM $quoted", null).use { c ->
                    if (c.moveToFirst()) c.getLong(0) else 0L
                }
                val firstSig = if (count > 0L) {
                    readBoundaryRowSignature(plainDb, quoted, ascending = true)
                } else {
                    null
                }
                val lastSig = if (count > 1L) {
                    readBoundaryRowSignature(plainDb, quoted, ascending = false)
                } else {
                    firstSig
                }
                TableSnapshot(
                    name = table,
                    rowCount = count,
                    firstRowSignature = firstSig,
                    lastRowSignature = lastSig
                )
            }

            PlaintextSnapshot(
                version = version,
                schemaObjects = schemaObjects,
                tables = tableSnapshots
            )
        } finally {
            plainDb.close()
        }
    }

    private fun verifyMigratedDatabase(
        migratingFile: File,
        keyLiteral: ByteArray,
        expected: PlaintextSnapshot
    ) {
        val db = SQLiteDatabase.openDatabase(
            migratingFile.absolutePath,
            keyLiteral,
            null,
            SQLiteDatabase.OPEN_READONLY,
            nonDestructiveErrorHandler,
            null
        )
        try {
            if (!verifyIntegrityOk(db)) {
                throw MigrationVerificationException("Encrypted migration database failed PRAGMA integrity_check")
            }
            if (db.version != expected.version) {
                throw MigrationVerificationException(
                    "Database version mismatch after export: expected ${expected.version}, got ${db.version}"
                )
            }

            val actualObjects = LinkedHashSet<Pair<String, String>>()
            db.rawQuery(
                "SELECT type, name FROM sqlite_master WHERE name NOT LIKE 'sqlite_%' AND name NOT LIKE 'android_metadata' ORDER BY type, name",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    actualObjects.add(cursor.getString(0) to cursor.getString(1))
                }
            }
            if (!actualObjects.containsAll(expected.schemaObjects)) {
                val missing = expected.schemaObjects - actualObjects
                throw MigrationVerificationException("Missing schema objects after migration: $missing")
            }

            for (tableExpected in expected.tables) {
                val quoted = quoteIdent(tableExpected.name)
                val actualCount = db.rawQuery("SELECT COUNT(*) FROM $quoted", null).use { c ->
                    if (c.moveToFirst()) c.getLong(0) else -1L
                }
                if (actualCount != tableExpected.rowCount) {
                    throw MigrationVerificationException(
                        "Row count mismatch in '${tableExpected.name}': expected ${tableExpected.rowCount}, got $actualCount"
                    )
                }
                if (actualCount > 0L) {
                    val actualFirst = readBoundaryRowSignature(db, quoted, ascending = true)
                    if (actualFirst != tableExpected.firstRowSignature) {
                        throw MigrationVerificationException(
                            "First row content mismatch in '${tableExpected.name}'"
                        )
                    }
                    val actualLast = if (actualCount > 1L) {
                        readBoundaryRowSignature(db, quoted, ascending = false)
                    } else {
                        actualFirst
                    }
                    if (actualLast != tableExpected.lastRowSignature) {
                        throw MigrationVerificationException(
                            "Last row content mismatch in '${tableExpected.name}'"
                        )
                    }
                }
            }
        } finally {
            db.close()
        }
    }

    private fun verifyFinalDatabaseOpens(
        dbFile: File,
        keyLiteral: ByteArray,
        expectedVersion: Int
    ): Boolean {
        if (!dbFile.exists() || isPlaintextSqliteHeader(dbFile)) return false
        return try {
            val db = SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                keyLiteral,
                null,
                SQLiteDatabase.OPEN_READONLY,
                nonDestructiveErrorHandler,
                null
            )
            try {
                verifyIntegrityOk(db) && db.version == expectedVersion
            } finally {
                db.close()
            }
        } catch (_: Throwable) {
            false
        }
    }

    private fun verifyIntegrityOk(db: SQLiteDatabase): Boolean {
        return db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
            cursor.moveToFirst() && cursor.getString(0).equals("ok", ignoreCase = true)
        }
    }

    private fun readBoundaryRowSignature(
        db: android.database.sqlite.SQLiteDatabase,
        quotedTable: String,
        ascending: Boolean
    ): String? {
        val dir = if (ascending) "ASC" else "DESC"
        val queryWithRowId = "SELECT * FROM $quotedTable ORDER BY rowid $dir LIMIT 1"
        return runCatching {
            db.rawQuery(queryWithRowId, null).use { formatCursorRow(it) }
        }.getOrElse {
            db.rawQuery("SELECT * FROM $quotedTable LIMIT 1", null).use { formatCursorRow(it) }
        }
    }

    private fun readBoundaryRowSignature(
        db: SQLiteDatabase,
        quotedTable: String,
        ascending: Boolean
    ): String? {
        val dir = if (ascending) "ASC" else "DESC"
        val queryWithRowId = "SELECT * FROM $quotedTable ORDER BY rowid $dir LIMIT 1"
        return runCatching {
            db.rawQuery(queryWithRowId, null).use { formatCursorRow(it) }
        }.getOrElse {
            db.rawQuery("SELECT * FROM $quotedTable LIMIT 1", null).use { formatCursorRow(it) }
        }
    }

    private fun formatCursorRow(cursor: Cursor): String? {
        if (!cursor.moveToFirst()) return null
        val sb = StringBuilder()
        for (i in 0 until cursor.columnCount) {
            if (i > 0) sb.append('|')
            sb.append(cursor.getColumnName(i)).append('=')
            when (cursor.getType(i)) {
                Cursor.FIELD_TYPE_NULL -> sb.append("<null>")
                Cursor.FIELD_TYPE_INTEGER -> sb.append("I:").append(cursor.getLong(i))
                Cursor.FIELD_TYPE_FLOAT -> sb.append("F:").append(cursor.getDouble(i))
                Cursor.FIELD_TYPE_STRING -> sb.append("S:").append(cursor.getString(i))
                Cursor.FIELD_TYPE_BLOB -> sb.append("B:").append(cursor.getBlob(i).size)
                else -> sb.append("?")
            }
        }
        return sb.toString()
    }

    private fun quoteIdent(identifier: String): String =
        "\"${identifier.replace("\"", "\"\"")}\""

    private fun migratingFileFor(dbFile: File): File = File("${dbFile.path}.migrating")
    private fun backupFileFor(dbFile: File): File = File("${dbFile.path}.bak")
    private fun commitMarkerFor(dbFile: File): File = File("${dbFile.path}.migrating.committed")

    private fun moveDbAndSidecars(from: File, to: File) {
        deleteDbWithSidecars(to)
        if (!from.renameTo(to)) {
            throw IOException("Unable to move ${from.name} to ${to.name}")
        }
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            val sidecar = File("${from.path}$suffix")
            if (sidecar.exists()) {
                val targetSidecar = File("${to.path}$suffix")
                if (!sidecar.renameTo(targetSidecar)) {
                    sidecar.delete()
                }
            }
        }
    }

    private fun restoreSidecarsAndMain(from: File, to: File) {
        if (from.exists()) {
            if (to.exists()) to.delete()
            from.renameTo(to)
        }
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            val backupSidecar = File("${from.path}$suffix")
            if (backupSidecar.exists()) {
                val targetSidecar = File("${to.path}$suffix")
                if (targetSidecar.exists()) targetSidecar.delete()
                backupSidecar.renameTo(targetSidecar)
            }
        }
    }

    private fun deleteDbWithSidecars(mainFile: File) {
        if (mainFile.exists()) {
            mainFile.delete()
        }
        deleteSidecarsOnly(mainFile)
    }

    private fun deleteSidecarsOnly(mainFile: File) {
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            val f = File("${mainFile.path}$suffix")
            if (f.exists()) f.delete()
        }
    }
}
