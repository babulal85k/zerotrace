package com.connect.chat.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.KeyStoreException
import java.security.MessageDigest
import java.security.ProviderException
import java.security.SecureRandom
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

sealed class DatabaseKeyException(
    message: String,
    cause: Throwable? = null
) : IllegalStateException(message, cause) {
    class MissingWrappedKeyException(dbName: String) :
        DatabaseKeyException("Encrypted database key material is missing for $dbName")

    class MissingKeystoreMasterKeyException(alias: String, cause: Throwable? = null) :
        DatabaseKeyException("Android Keystore wrapping key '$alias' is missing", cause)

    class InvalidatedKeystoreKeyException(alias: String, cause: Throwable? = null) :
        DatabaseKeyException("Android Keystore wrapping key '$alias' is permanently invalidated", cause)

    class CorruptedKeyMaterialException(message: String, cause: Throwable? = null) :
        DatabaseKeyException(message, cause)

    class TemporaryKeystoreException(message: String, cause: Throwable? = null) :
        DatabaseKeyException(message, cause)
}

data class WrappedKeyPayload(
    val iv: ByteArray,
    val ciphertext: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is WrappedKeyPayload) return false
        return iv.contentEquals(other.iv) && ciphertext.contentEquals(other.ciphertext)
    }

    override fun hashCode(): Int = 31 * iv.contentHashCode() + ciphertext.contentHashCode()
}

interface KeyWrappingCipher {
    fun hasMasterKey(): Boolean
    fun wrapKey(plainKey: ByteArray, associatedData: ByteArray): WrappedKeyPayload
    fun unwrapKey(payload: WrappedKeyPayload, associatedData: ByteArray): ByteArray
}

interface WrappedKeyStorage {
    fun exists(dbName: String): Boolean
    fun read(dbName: String): ByteArray?
    fun writeAtomic(dbName: String, encodedBlob: ByteArray)
    fun delete(dbName: String)
}

class AndroidKeyStoreDatabaseKeyWrapper(
    private val keyAlias: String = DB_KEY_ALIAS
) : KeyWrappingCipher {

    override fun hasMasterKey(): Boolean {
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            ks.containsAlias(keyAlias)
        } catch (_: Throwable) {
            false
        }
    }

    override fun wrapKey(plainKey: ByteArray, associatedData: ByteArray): WrappedKeyPayload {
        val secretKey = getOrCreateMasterKey()
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            cipher.updateAAD(associatedData)
            val iv = cipher.iv
                ?: throw DatabaseKeyException.TemporaryKeystoreException("Keystore cipher returned null IV")
            val ciphertext = cipher.doFinal(plainKey)
            WrappedKeyPayload(iv = iv, ciphertext = ciphertext)
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw DatabaseKeyException.InvalidatedKeystoreKeyException(keyAlias, e)
        } catch (e: UnrecoverableKeyException) {
            throw DatabaseKeyException.InvalidatedKeystoreKeyException(keyAlias, e)
        } catch (e: GeneralSecurityException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Unable to wrap DB key", e)
        } catch (e: ProviderException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Keystore provider error during wrap", e)
        }
    }

    override fun unwrapKey(payload: WrappedKeyPayload, associatedData: ByteArray): ByteArray {
        val secretKey = loadExistingMasterKey()
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_BITS, payload.iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            cipher.updateAAD(associatedData)
            cipher.doFinal(payload.ciphertext)
        } catch (e: AEADBadTagException) {
            throw DatabaseKeyException.CorruptedKeyMaterialException(
                "Wrapped database key failed GCM authentication tag verification",
                e
            )
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw DatabaseKeyException.InvalidatedKeystoreKeyException(keyAlias, e)
        } catch (e: UnrecoverableKeyException) {
            throw DatabaseKeyException.InvalidatedKeystoreKeyException(keyAlias, e)
        } catch (e: GeneralSecurityException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Unable to unwrap DB key", e)
        } catch (e: ProviderException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Keystore provider error during unwrap", e)
        }
    }

    @Synchronized
    private fun getOrCreateMasterKey(): SecretKey {
        val ks = loadKeyStore()
        try {
            if (ks.containsAlias(keyAlias)) {
                val existing = ks.getKey(keyAlias, null) as? SecretKey
                    ?: throw DatabaseKeyException.InvalidatedKeystoreKeyException(keyAlias)
                return existing
            }
        } catch (e: UnrecoverableKeyException) {
            throw DatabaseKeyException.InvalidatedKeystoreKeyException(keyAlias, e)
        } catch (e: KeyStoreException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Keystore lookup error", e)
        }

        return try {
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (e: GeneralSecurityException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Failed to create DB Keystore master key", e)
        } catch (e: ProviderException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Keystore provider error creating master key", e)
        }
    }

    private fun loadExistingMasterKey(): SecretKey {
        val ks = loadKeyStore()
        return try {
            if (!ks.containsAlias(keyAlias)) {
                throw DatabaseKeyException.MissingKeystoreMasterKeyException(keyAlias)
            }
            (ks.getKey(keyAlias, null) as? SecretKey)
                ?: throw DatabaseKeyException.InvalidatedKeystoreKeyException(keyAlias)
        } catch (e: DatabaseKeyException) {
            throw e
        } catch (e: UnrecoverableKeyException) {
            throw DatabaseKeyException.InvalidatedKeystoreKeyException(keyAlias, e)
        } catch (e: GeneralSecurityException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Keystore access error", e)
        } catch (e: ProviderException) {
            throw DatabaseKeyException.TemporaryKeystoreException("Keystore provider unavailable", e)
        }
    }

    private fun loadKeyStore(): KeyStore {
        return try {
            KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        } catch (e: Exception) {
            throw DatabaseKeyException.TemporaryKeystoreException("Failed to initialize AndroidKeyStore", e)
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        const val DB_KEY_ALIAS = "zerotrace_db_key_wrapper"
    }
}

class FileWrappedKeyStorage(
    private val keysDirectory: File
) : WrappedKeyStorage {

    override fun exists(dbName: String): Boolean = keyFile(dbName).exists()

    override fun read(dbName: String): ByteArray? {
        val file = keyFile(dbName)
        if (!file.exists()) return null
        return file.readBytes()
    }

    override fun writeAtomic(dbName: String, encodedBlob: ByteArray) {
        if (!keysDirectory.exists()) {
            keysDirectory.mkdirs()
        }
        val target = keyFile(dbName)
        val tmp = File(keysDirectory, "${target.name}.tmp")
        FileOutputStream(tmp).use { fos ->
            fos.write(encodedBlob)
            fos.flush()
            runCatching { fos.fd.sync() }
        }
        if (target.exists() && !target.delete()) {
            tmp.delete()
            throw IllegalStateException("Unable to replace wrapped key file ${target.name}")
        }
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IllegalStateException("Unable to commit wrapped key file ${target.name}")
        }
    }

    override fun delete(dbName: String) {
        val target = keyFile(dbName)
        if (target.exists()) {
            target.delete()
        }
        val tmp = File(keysDirectory, "${target.name}.tmp")
        if (tmp.exists()) {
            tmp.delete()
        }
    }

    internal fun keyFile(dbName: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(dbName.toByteArray(StandardCharsets.UTF_8))
        val hashPrefix = digest.take(12).joinToString("") { "%02x".format(it) }
        val safeStem = dbName.substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(40)
            .ifBlank { "db" }
        return File(keysDirectory, "${safeStem}_$hashPrefix.ztdk")
    }
}

/**
 * Manages the 256-bit SQLCipher database encryption key, wrapped by a dedicated
 * Android Keystore AES-256-GCM wrapping key (`zerotrace_db_key_wrapper`).
 *
 * Binary wrapped key format (.ztdk):
 * [4B MAGIC "ZTDK"][1B VERSION=1][1B IV_LEN][IV_LEN bytes IV][4B CIPHER_LEN][CIPHER+TAG]
 */
class DatabaseKeyManager(
    private val keyWrappingCipher: KeyWrappingCipher,
    private val wrappedKeyStorage: WrappedKeyStorage,
    private val secureRandom: SecureRandom = SecureRandom()
) {
    private val keyLock = Any()

    fun hasStoredKey(dbName: String): Boolean = synchronized(keyLock) {
        wrappedKeyStorage.exists(dbName)
    }

    fun getExistingKey(dbName: String): ByteArray = synchronized(keyLock) {
        val blob = wrappedKeyStorage.read(dbName)
            ?: throw DatabaseKeyException.MissingWrappedKeyException(dbName)
        val payload = decodeBlob(blob)
        val unwrapped = keyWrappingCipher.unwrapKey(payload, associatedDataFor(dbName))
        if (unwrapped.size != DATABASE_KEY_BYTES) {
            zeroBytes(unwrapped)
            throw DatabaseKeyException.CorruptedKeyMaterialException(
                "Unwrapped database key had invalid length: ${unwrapped.size}"
            )
        }
        unwrapped
    }

    fun getOrCreateKey(dbName: String, allowCreate: Boolean): ByteArray = synchronized(keyLock) {
        if (wrappedKeyStorage.exists(dbName)) {
            return@synchronized getExistingKey(dbName)
        }
        if (!allowCreate) {
            throw DatabaseKeyException.MissingWrappedKeyException(dbName)
        }

        val rawKey = ByteArray(DATABASE_KEY_BYTES)
        var verifiedKey: ByteArray? = null
        var committed = false
        try {
            secureRandom.nextBytes(rawKey)
            val aad = associatedDataFor(dbName)
            val wrapped = keyWrappingCipher.wrapKey(rawKey, aad)
            val encoded = encodeBlob(wrapped)
            wrappedKeyStorage.writeAtomic(dbName, encoded)
            committed = true

            // Verify immediate read-back & unwrap before exposing the key
            verifiedKey = getExistingKey(dbName)
            if (!verifiedKey.contentEquals(rawKey)) {
                throw DatabaseKeyException.CorruptedKeyMaterialException(
                    "Database key round-trip verification mismatch"
                )
            }
            val result = verifiedKey
            verifiedKey = null
            return@synchronized result
        } catch (t: Throwable) {
            zeroBytes(verifiedKey)
            if (committed) {
                // Only clean up when we just created a brand-new key and read-back failed before any DB used it
                runCatching { wrappedKeyStorage.delete(dbName) }
            }
            throw t
        } finally {
            zeroBytes(rawKey)
        }
    }

    fun toSqlCipherRawKeyLiteral(rawKey32: ByteArray): ByteArray {
        if (rawKey32.size != DATABASE_KEY_BYTES) {
            throw DatabaseKeyException.CorruptedKeyMaterialException(
                "Expected $DATABASE_KEY_BYTES-byte raw database key, got ${rawKey32.size}"
            )
        }
        val literal = ByteArray(3 + DATABASE_KEY_BYTES * 2)
        literal[0] = 'x'.code.toByte()
        literal[1] = '\''.code.toByte()
        var idx = 2
        for (b in rawKey32) {
            val v = b.toInt() and 0xFF
            literal[idx++] = HEX_CHARS[v ushr 4]
            literal[idx++] = HEX_CHARS[v and 0x0F]
        }
        literal[idx] = '\''.code.toByte()
        return literal
    }

    private fun associatedDataFor(dbName: String): ByteArray =
        "ZeroTraceDBKeyV1:$dbName".toByteArray(StandardCharsets.UTF_8)

    private fun encodeBlob(payload: WrappedKeyPayload): ByteArray {
        if (payload.iv.size !in MIN_IV_BYTES..MAX_IV_BYTES || payload.ciphertext.isEmpty()) {
            throw DatabaseKeyException.CorruptedKeyMaterialException("Invalid wrapped key payload parameters")
        }
        val baos = ByteArrayOutputStream(6 + payload.iv.size + 4 + payload.ciphertext.size)
        DataOutputStream(baos).use { out ->
            out.write(MAGIC)
            out.writeByte(FORMAT_VERSION.toInt())
            out.writeByte(payload.iv.size)
            out.write(payload.iv)
            out.writeInt(payload.ciphertext.size)
            out.write(payload.ciphertext)
        }
        return baos.toByteArray()
    }

    private fun decodeBlob(blob: ByteArray): WrappedKeyPayload {
        if (blob.size < 12) {
            throw DatabaseKeyException.CorruptedKeyMaterialException("Wrapped key blob too short (${blob.size} bytes)")
        }
        return try {
            DataInputStream(blob.inputStream()).use { input ->
                val magic = ByteArray(4)
                input.readFully(magic)
                if (!magic.contentEquals(MAGIC)) {
                    throw DatabaseKeyException.CorruptedKeyMaterialException("Invalid wrapped key magic header")
                }
                val version = input.readByte()
                if (version != FORMAT_VERSION) {
                    throw DatabaseKeyException.CorruptedKeyMaterialException("Unsupported wrapped key version: $version")
                }
                val ivLen = input.readUnsignedByte()
                if (ivLen !in MIN_IV_BYTES..MAX_IV_BYTES) {
                    throw DatabaseKeyException.CorruptedKeyMaterialException("Invalid GCM IV length: $ivLen")
                }
                val iv = ByteArray(ivLen)
                input.readFully(iv)
                val cipherLen = input.readInt()
                if (cipherLen < MIN_CIPHERTEXT_BYTES || cipherLen > MAX_CIPHERTEXT_BYTES) {
                    throw DatabaseKeyException.CorruptedKeyMaterialException("Invalid wrapped ciphertext length: $cipherLen")
                }
                val ciphertext = ByteArray(cipherLen)
                input.readFully(ciphertext)
                if (input.read() != -1) {
                    throw DatabaseKeyException.CorruptedKeyMaterialException("Unexpected trailing bytes in key blob")
                }
                WrappedKeyPayload(iv = iv, ciphertext = ciphertext)
            }
        } catch (e: DatabaseKeyException) {
            throw e
        } catch (e: Exception) {
            throw DatabaseKeyException.CorruptedKeyMaterialException("Malformed wrapped key blob", e)
        }
    }

    companion object {
        const val DATABASE_KEY_BYTES = 32
        private const val FORMAT_VERSION: Byte = 1
        private const val MIN_IV_BYTES = 12
        private const val MAX_IV_BYTES = 32
        private const val MIN_CIPHERTEXT_BYTES = 32 // 16-byte+ ciphertext + 16-byte GCM tag (for 32B key -> 48B)
        private const val MAX_CIPHERTEXT_BYTES = 1024
        private val MAGIC = byteArrayOf('Z'.code.toByte(), 'T'.code.toByte(), 'D'.code.toByte(), 'K'.code.toByte())
        private val HEX_CHARS = "0123456789abcdef".toByteArray(StandardCharsets.US_ASCII)

        fun zeroBytes(bytes: ByteArray?) {
            bytes?.fill(0)
        }

        fun default(context: Context): DatabaseKeyManager {
            val appCtx = context.applicationContext ?: context
            val baseDir = appCtx.noBackupFilesDir ?: appCtx.filesDir
            val keysDir = File(baseDir, "zerotrace_db_keys")
            return DatabaseKeyManager(
                keyWrappingCipher = AndroidKeyStoreDatabaseKeyWrapper(),
                wrappedKeyStorage = FileWrappedKeyStorage(keysDir)
            )
        }
    }
}
