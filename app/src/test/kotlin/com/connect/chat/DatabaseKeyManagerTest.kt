package com.connect.chat

import com.connect.chat.data.local.AndroidKeyStoreDatabaseKeyWrapper
import com.connect.chat.data.local.DatabaseKeyException
import com.connect.chat.data.local.DatabaseKeyManager
import com.connect.chat.data.local.FileWrappedKeyStorage
import com.connect.chat.data.local.KeyWrappingCipher
import com.connect.chat.data.local.VaultCryptoManager
import com.connect.chat.data.local.WrappedKeyPayload
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class DatabaseKeyManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeKeyWrappingCipher : KeyWrappingCipher {
        private val aesKey: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        var masterKeyPresent: Boolean = true
        var masterKeyInvalidated: Boolean = false
        var failNextWrapWithTransient: Boolean = false
        var failNextUnwrapWithTransient: Boolean = false

        override fun hasMasterKey(): Boolean = masterKeyPresent

        override fun wrapKey(plainKey: ByteArray, associatedData: ByteArray): WrappedKeyPayload {
            if (failNextWrapWithTransient) {
                failNextWrapWithTransient = false
                throw DatabaseKeyException.TemporaryKeystoreException("Simulated transient Keystore wrap error")
            }
            if (masterKeyInvalidated) {
                throw DatabaseKeyException.InvalidatedKeystoreKeyException("test_alias")
            }
            masterKeyPresent = true
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, aesKey)
            cipher.updateAAD(associatedData)
            return WrappedKeyPayload(iv = cipher.iv, ciphertext = cipher.doFinal(plainKey))
        }

        override fun unwrapKey(payload: WrappedKeyPayload, associatedData: ByteArray): ByteArray {
            if (failNextUnwrapWithTransient) {
                failNextUnwrapWithTransient = false
                throw DatabaseKeyException.TemporaryKeystoreException("Simulated transient Keystore unwrap error")
            }
            if (!masterKeyPresent) {
                throw DatabaseKeyException.MissingKeystoreMasterKeyException("test_alias")
            }
            if (masterKeyInvalidated) {
                throw DatabaseKeyException.InvalidatedKeystoreKeyException("test_alias")
            }
            return try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(128, payload.iv))
                cipher.updateAAD(associatedData)
                cipher.doFinal(payload.ciphertext)
            } catch (e: javax.crypto.AEADBadTagException) {
                throw DatabaseKeyException.CorruptedKeyMaterialException("Bad GCM tag", e)
            }
        }
    }

    private fun newManager(cipher: FakeKeyWrappingCipher = FakeKeyWrappingCipher()): Pair<DatabaseKeyManager, FileWrappedKeyStorage> {
        val storage = FileWrappedKeyStorage(tempFolder.newFolder("db_keys"))
        return DatabaseKeyManager(cipher, storage) to storage
    }

    @Test
    fun generatesRandom256BitKey_wrapsUnwrapsAndFormatsSqlCipherLiteral() {
        val (manager, storage) = newManager()
        val key1 = manager.getOrCreateKey("connect_device_vault.db", allowCreate = true)
        assertEquals(32, key1.size)
        assertTrue(storage.exists("connect_device_vault.db"))

        // Re-reading returns the exact same unwrapped 256-bit key
        val key1Again = manager.getExistingKey("connect_device_vault.db")
        assertArrayEquals(key1, key1Again)

        // Raw key literal format is x'<64 hex chars>'
        val literal = manager.toSqlCipherRawKeyLiteral(key1)
        val literalText = String(literal, StandardCharsets.US_ASCII)
        assertEquals(67, literal.size)
        assertTrue(literalText.matches(Regex("^x'[0-9a-f]{64}'$")))

        // Different database gets an independent random 256-bit key
        val key2 = manager.getOrCreateKey("other_test.db", allowCreate = true)
        assertEquals(32, key2.size)
        assertFalse(key1.contentEquals(key2))

        DatabaseKeyManager.zeroBytes(key1)
        assertTrue(key1.all { it == 0.toByte() })
    }

    @Test
    fun wrappedKeyBlob_isNotPlaintextAndRejectsAadMismatch() {
        val (manager, storage) = newManager()
        val raw = manager.getOrCreateKey("connect_device_vault.db", allowCreate = true)
        val blob = storage.read("connect_device_vault.db")!!

        // Must carry ZTDK header and never expose raw 32-byte key in file
        assertEquals("ZTDK", String(blob.copyOfRange(0, 4), StandardCharsets.US_ASCII))
        assertFalse(blob.toList().windowed(raw.size).any { it.toByteArray().contentEquals(raw) })

        // Copying the wrapped blob under a different DB name fails GCM AAD check
        storage.writeAtomic("wrong_db.db", blob)
        try {
            manager.getExistingKey("wrong_db.db")
            fail("Expected CorruptedKeyMaterialException due to AAD mismatch")
        } catch (_: DatabaseKeyException.CorruptedKeyMaterialException) {
            // Expected
        }
    }

    @Test
    fun missingWrappedKey_withAllowCreateFalse_failsClosedWithoutCreatingKey() {
        val (manager, storage) = newManager()
        assertFalse(manager.hasStoredKey("connect_device_vault.db"))

        try {
            manager.getOrCreateKey("connect_device_vault.db", allowCreate = false)
            fail("Expected MissingWrappedKeyException")
        } catch (_: DatabaseKeyException.MissingWrappedKeyException) {
            // Expected
        }
        assertFalse(storage.exists("connect_device_vault.db"))
    }

    @Test
    fun missingKeystoreMasterKey_throwsDistinctExceptionAndPreservesBlob() {
        val cipher = FakeKeyWrappingCipher()
        val (manager, storage) = newManager(cipher)
        manager.getOrCreateKey("connect_device_vault.db", allowCreate = true)
        val originalBlob = storage.read("connect_device_vault.db")!!

        cipher.masterKeyPresent = false
        try {
            manager.getOrCreateKey("connect_device_vault.db", allowCreate = true)
            fail("Expected MissingKeystoreMasterKeyException")
        } catch (_: DatabaseKeyException.MissingKeystoreMasterKeyException) {
            // Expected
        }
        assertArrayEquals(originalBlob, storage.read("connect_device_vault.db"))
    }

    @Test
    fun invalidatedKeystoreKey_throwsDistinctExceptionAndPreservesBlob() {
        val cipher = FakeKeyWrappingCipher()
        val (manager, storage) = newManager(cipher)
        manager.getOrCreateKey("connect_device_vault.db", allowCreate = true)
        val originalBlob = storage.read("connect_device_vault.db")!!

        cipher.masterKeyInvalidated = true
        try {
            manager.getExistingKey("connect_device_vault.db")
            fail("Expected InvalidatedKeystoreKeyException")
        } catch (_: DatabaseKeyException.InvalidatedKeystoreKeyException) {
            // Expected
        }
        assertArrayEquals(originalBlob, storage.read("connect_device_vault.db"))
    }

    @Test
    fun corruptedKeyBlob_throwsCorruptedKeyMaterialExceptionAndNeverOverwrites() {
        val (manager, storage) = newManager()
        manager.getOrCreateKey("connect_device_vault.db", allowCreate = true)
        val validBlob = storage.read("connect_device_vault.db")!!

        // Flip byte in ciphertext/GCM tag
        val tampered = validBlob.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()
        storage.writeAtomic("connect_device_vault.db", tampered)

        try {
            manager.getOrCreateKey("connect_device_vault.db", allowCreate = true)
            fail("Expected CorruptedKeyMaterialException on tampered GCM ciphertext")
        } catch (_: DatabaseKeyException.CorruptedKeyMaterialException) {
            // Expected
        }
        assertArrayEquals(tampered, storage.read("connect_device_vault.db"))

        // Bad magic header
        storage.writeAtomic("bad_magic.db", "BADMAGIC_PAYLOAD_DATA".toByteArray())
        try {
            manager.getExistingKey("bad_magic.db")
            fail("Expected CorruptedKeyMaterialException on bad magic")
        } catch (_: DatabaseKeyException.CorruptedKeyMaterialException) {
            // Expected
        }
    }

    @Test
    fun temporaryKeystoreError_throwsDistinctExceptionAndRecoversOnRetry() {
        val cipher = FakeKeyWrappingCipher()
        val (manager, storage) = newManager(cipher)
        val created = manager.getOrCreateKey("connect_device_vault.db", allowCreate = true)
        val blob = storage.read("connect_device_vault.db")!!

        cipher.failNextUnwrapWithTransient = true
        try {
            manager.getExistingKey("connect_device_vault.db")
            fail("Expected TemporaryKeystoreException")
        } catch (_: DatabaseKeyException.TemporaryKeystoreException) {
            // Expected
        }
        assertArrayEquals(blob, storage.read("connect_device_vault.db"))

        // Subsequent retry succeeds without data loss
        val retried = manager.getExistingKey("connect_device_vault.db")
        assertArrayEquals(created, retried)
    }

    @Test
    fun databaseKeyAlias_isSeparateFromVaultKeyAlias() {
        assertNotEquals(VaultCryptoManager.KEY_ALIAS, AndroidKeyStoreDatabaseKeyWrapper.DB_KEY_ALIAS)
    }
}
