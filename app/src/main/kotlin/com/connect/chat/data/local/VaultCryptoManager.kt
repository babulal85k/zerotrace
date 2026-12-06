package com.connect.chat.data.local

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import android.webkit.MimeTypeMap
import com.connect.chat.data.local.models.VaultCategory
import com.connect.chat.data.local.models.VaultFileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VaultEncryptionVerification(
    val isEncrypted: Boolean,
    val algorithm: String,
    val keyAlias: String,
    val keyInAndroidKeystore: Boolean,
    val ivLengthBytes: Int,
    val ciphertextBytes: Long,
    val headerVerified: Boolean
)

/**
 * VaultCryptoManager handles real on-device AES-256-GCM file encryption & decryption
 * using keys stored inside AndroidKeyStore.
 *
 * File format (.ztvault):
 * [4 bytes MAGIC "ZTV1"][1 byte IV_LEN (12)][IV_LEN bytes IV][4 bytes CIPHER_LEN][CIPHER + GCM_TAG]
 */
object VaultCryptoManager {
    private const val TAG = "VaultCryptoManager"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val KEY_ALIAS = "zerotrace_vault_master_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private val MAGIC = byteArrayOf('Z'.code.toByte(), 'T'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())
    private const val MAX_VAULT_IMPORT_BYTES = 25L * 1024L * 1024L

    fun encryptedVaultDir(context: Context): File {
        val dir = File(context.filesDir, "zerotrace_vault_encrypted")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun previewCacheDir(context: Context): File {
        val dir = File(context.cacheDir, "vault_preview")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun clearPreviewCache(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "vault_preview")
            if (dir.exists()) dir.deleteRecursively()
        }
    }

    fun clearAllEncryptedFiles(context: Context) {
        runCatching {
            val dir = File(context.filesDir, "zerotrace_vault_encrypted")
            if (dir.exists()) dir.deleteRecursively()
        }
        clearPreviewCache(context)
    }

    fun hasKeystoreKey(): Boolean {
        return runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            keyStore.containsAlias(KEY_ALIAS)
        }.getOrDefault(false)
    }

    @Synchronized
    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    suspend fun importAndEncryptUri(
        context: Context,
        uri: Uri,
        forcedCategory: VaultCategory? = null
    ): Result<VaultFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "vault_item_${System.currentTimeMillis()}"
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                        }
                    }
                }
            }

            val mimeType = resolver.getType(uri)
                ?: guessMimeFromName(displayName)
                ?: "application/octet-stream"

            val plainBytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_VAULT_IMPORT_BYTES) {
                        error("File exceeds 25 MB Vault import limit.")
                    }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: error("Unable to read selected file.")

            if (plainBytes.isEmpty()) {
                error("Cannot encrypt an empty file.")
            }

            val category = forcedCategory ?: classifyCategory(mimeType, displayName)
            val id = UUID.randomUUID().toString()
            val safeName = sanitizeName(displayName)
            val destFile = File(encryptedVaultDir(context), "${id.take(12)}_${safeName}.ztvault")

            val key = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainBytes)

            DataOutputStream(destFile.outputStream().buffered()).use { out ->
                out.write(MAGIC)
                out.writeByte(iv.size)
                out.write(iv)
                out.writeInt(cipherBytes.size)
                out.write(cipherBytes)
                out.flush()
            }

            VaultFileItem(
                id = id,
                originalName = safeName,
                mimeType = mimeType,
                category = category,
                encryptedPath = destFile.absolutePath,
                sizeBytes = plainBytes.size.toLong(),
                encryptedSizeBytes = destFile.length(),
                createdAt = System.currentTimeMillis(),
                keyAlias = KEY_ALIAS
            )
        }.onFailure {
            Log.e(TAG, "Vault encryption failed", it)
        }
    }

    suspend fun decryptBytes(item: VaultFileItem): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(item.encryptedPath)
            if (!file.exists()) error("Encrypted file missing on disk.")

            DataInputStream(file.inputStream().buffered()).use { input ->
                val magic = ByteArray(4)
                input.readFully(magic)
                if (!magic.contentEquals(MAGIC)) {
                    error("Invalid encrypted vault header.")
                }
                val ivLen = input.readUnsignedByte()
                if (ivLen !in 12..16) error("Invalid IV length.")
                val iv = ByteArray(ivLen)
                input.readFully(iv)
                val cipherLen = input.readInt()
                if (cipherLen <= 0 || cipherLen > MAX_VAULT_IMPORT_BYTES + 1024) {
                    error("Corrupted ciphertext length.")
                }
                val cipherBytes = ByteArray(cipherLen)
                input.readFully(cipherBytes)

                val key = getOrCreateMasterKey()
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                cipher.doFinal(cipherBytes)
            }
        }
    }

    suspend fun decryptToTempPreviewFile(context: Context, item: VaultFileItem): Result<File> =
        withContext(Dispatchers.IO) {
            decryptBytes(item).mapCatching { plainBytes ->
                clearPreviewCache(context)
                val previewFile = File(previewCacheDir(context), "preview_${item.id.take(8)}_${sanitizeName(item.originalName)}")
                previewFile.writeBytes(plainBytes)
                previewFile
            }
        }

    suspend fun exportDecryptedToDevice(context: Context, item: VaultFileItem): Result<String> =
        withContext(Dispatchers.IO) {
            decryptBytes(item).mapCatching { plainBytes ->
                val cleanName = sanitizeName(item.originalName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val (collection, relPath, label) = when (item.category) {
                        VaultCategory.PHOTOS -> Triple(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            "${Environment.DIRECTORY_PICTURES}/ZeroTrace",
                            "Pictures/ZeroTrace"
                        )
                        VaultCategory.VIDEOS -> Triple(
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                            "${Environment.DIRECTORY_MOVIES}/ZeroTrace",
                            "Movies/ZeroTrace"
                        )
                        VaultCategory.AUDIO -> Triple(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            "${Environment.DIRECTORY_MUSIC}/ZeroTrace",
                            "Music/ZeroTrace"
                        )
                        VaultCategory.DOCUMENTS, VaultCategory.PROTECTED -> Triple(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            "${Environment.DIRECTORY_DOWNLOADS}/ZeroTrace",
                            "Downloads/ZeroTrace"
                        )
                    }

                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                        put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(collection, values)
                        ?: error("Could not create export entry.")
                    try {
                        resolver.openOutputStream(uri)?.use { it.write(plainBytes) }
                            ?: error("Could not write exported file.")
                        values.clear()
                        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    } catch (t: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }
                        throw t
                    }
                    "Exported decrypted file to $label/$cleanName"
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "ZeroTrace"
                    )
                    if (!dir.exists()) dir.mkdirs()
                    File(dir, cleanName).writeBytes(plainBytes)
                    "Exported decrypted file to Downloads/ZeroTrace/$cleanName"
                }
            }
        }

    suspend fun verifyEncryption(item: VaultFileItem): VaultEncryptionVerification = withContext(Dispatchers.IO) {
        val file = File(item.encryptedPath)
        val hasKey = hasKeystoreKey()
        if (!file.exists()) {
            return@withContext VaultEncryptionVerification(
                isEncrypted = false,
                algorithm = "AES-256-GCM",
                keyAlias = item.keyAlias,
                keyInAndroidKeystore = hasKey,
                ivLengthBytes = 0,
                ciphertextBytes = 0L,
                headerVerified = false
            )
        }
        runCatching {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val magic = ByteArray(4)
                input.readFully(magic)
                val ivLen = input.readUnsignedByte()
                val iv = ByteArray(ivLen)
                input.readFully(iv)
                val cipherLen = input.readInt()
                val headerOk = magic.contentEquals(MAGIC) && ivLen == 12 && cipherLen > 16
                VaultEncryptionVerification(
                    isEncrypted = headerOk && hasKey,
                    algorithm = "AES-256-GCM (NoPadding)",
                    keyAlias = item.keyAlias,
                    keyInAndroidKeystore = hasKey,
                    ivLengthBytes = ivLen,
                    ciphertextBytes = cipherLen.toLong(),
                    headerVerified = headerOk
                )
            }
        }.getOrElse {
            VaultEncryptionVerification(
                isEncrypted = false,
                algorithm = "AES-256-GCM",
                keyAlias = item.keyAlias,
                keyInAndroidKeystore = hasKey,
                ivLengthBytes = 0,
                ciphertextBytes = 0L,
                headerVerified = false
            )
        }
    }

    fun deleteEncryptedFile(item: VaultFileItem) {
        runCatching {
            val file = File(item.encryptedPath)
            if (file.exists()) file.delete()
        }
    }

    private fun classifyCategory(mimeType: String, name: String): VaultCategory {
        val lowerMime = mimeType.lowercase()
        val lowerName = name.lowercase()
        return when {
            lowerMime.startsWith("image/") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".webp") -> VaultCategory.PHOTOS
            lowerMime.startsWith("video/") || lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") -> VaultCategory.VIDEOS
            lowerMime.startsWith("audio/") || lowerName.endsWith(".m4a") || lowerName.endsWith(".mp3") ||
                lowerName.endsWith(".wav") -> VaultCategory.AUDIO
            lowerMime.startsWith("application/pdf") || lowerMime.startsWith("text/") ||
                lowerName.endsWith(".pdf") || lowerName.endsWith(".doc") || lowerName.endsWith(".docx") ||
                lowerName.endsWith(".txt") -> VaultCategory.DOCUMENTS
            else -> VaultCategory.PROTECTED
        }
    }

    private fun guessMimeFromName(name: String): String? {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isBlank()) return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }

    private fun sanitizeName(name: String): String =
        name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "vault_file" }
}
