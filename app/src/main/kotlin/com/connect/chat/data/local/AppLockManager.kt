package com.connect.chat.data.local

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Time abstraction so in-process countdowns use monotonic uptime while cross-reboot
 * persistence uses wall time + device boot count, and unit tests can run deterministically.
 */
interface LockTimeSource {
    fun monotonicTimeMs(): Long
    fun wallTimeMs(): Long
    fun bootCount(): Int
}

class AndroidLockTimeSource(context: Context) : LockTimeSource {
    private val appContext = context.applicationContext

    override fun monotonicTimeMs(): Long = SystemClock.elapsedRealtime()

    override fun wallTimeMs(): Long = System.currentTimeMillis()

    override fun bootCount(): Int {
        return runCatching {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
        }.getOrDefault(-1)
    }
}

/**
 * Persistence abstraction for `connect_lock_prefs` enabling synchronous atomic commits
 * in production and deterministic failure/corruption injection in unit tests.
 */
interface LockPreferencesStore {
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun getInt(key: String, defaultValue: Int): Int
    fun getLong(key: String, defaultValue: Long): Long
    fun getString(key: String): String?

    fun putBooleanAtomic(key: String, value: Boolean): Boolean
    fun putStringAtomic(key: String, value: String): Boolean
    fun removeKeyAtomic(key: String): Boolean
    fun writeLockoutStateAtomic(
        failedAttempts: Int,
        durationMs: Long,
        startMonoMs: Long,
        monoDeadlineMs: Long,
        startWallMs: Long,
        wallDeadlineMs: Long,
        bootCount: Int
    ): Boolean

    fun clearLockoutStateAtomic(): Boolean
    fun clearAllAtomic(): Boolean
}

class SharedPreferencesLockStore(context: Context, prefsName: String = PREFS_NAME) : LockPreferencesStore {
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        runCatching { prefs.getBoolean(key, defaultValue) }.getOrDefault(defaultValue)

    override fun getInt(key: String, defaultValue: Int): Int =
        runCatching { prefs.getInt(key, defaultValue) }.getOrDefault(defaultValue)

    override fun getLong(key: String, defaultValue: Long): Long =
        runCatching { prefs.getLong(key, defaultValue) }.getOrDefault(defaultValue)

    override fun getString(key: String): String? =
        runCatching { prefs.getString(key, null) }.getOrNull()

    override fun putBooleanAtomic(key: String, value: Boolean): Boolean =
        prefs.edit().putBoolean(key, value).commit()

    override fun putStringAtomic(key: String, value: String): Boolean =
        prefs.edit().putString(key, value).commit()

    override fun removeKeyAtomic(key: String): Boolean =
        prefs.edit().remove(key).commit()

    override fun writeLockoutStateAtomic(
        failedAttempts: Int,
        durationMs: Long,
        startMonoMs: Long,
        monoDeadlineMs: Long,
        startWallMs: Long,
        wallDeadlineMs: Long,
        bootCount: Int
    ): Boolean {
        return prefs.edit()
            .putInt(AppLockManager.KEY_FAILED_ATTEMPTS, failedAttempts)
            .putLong(AppLockManager.KEY_LOCKOUT_DURATION_MS, durationMs)
            .putLong(AppLockManager.KEY_LOCKOUT_START_MONO_MS, startMonoMs)
            .putLong(AppLockManager.KEY_LOCKOUT_MONO_DEADLINE_MS, monoDeadlineMs)
            .putLong(AppLockManager.KEY_LOCKOUT_START_WALL_MS, startWallMs)
            .putLong(AppLockManager.KEY_LOCKOUT_WALL_DEADLINE_MS, wallDeadlineMs)
            .putInt(AppLockManager.KEY_LOCKOUT_BOOT_COUNT, bootCount)
            .commit()
    }

    override fun clearLockoutStateAtomic(): Boolean {
        return prefs.edit()
            .remove(AppLockManager.KEY_FAILED_ATTEMPTS)
            .remove(AppLockManager.KEY_LOCKOUT_DURATION_MS)
            .remove(AppLockManager.KEY_LOCKOUT_START_MONO_MS)
            .remove(AppLockManager.KEY_LOCKOUT_MONO_DEADLINE_MS)
            .remove(AppLockManager.KEY_LOCKOUT_START_WALL_MS)
            .remove(AppLockManager.KEY_LOCKOUT_WALL_DEADLINE_MS)
            .remove(AppLockManager.KEY_LOCKOUT_BOOT_COUNT)
            .commit()
    }

    override fun clearAllAtomic(): Boolean =
        prefs.edit().clear().commit()

    companion object {
        const val PREFS_NAME = "connect_lock_prefs"
    }
}

data class PinLockoutState(
    val failedAttempts: Int = 0,
    val isLockedOut: Boolean = false,
    val remainingLockoutMs: Long = 0L
)

sealed class PinVerificationResult {
    data class Success(
        val migratedFromLegacy: Boolean = false,
        val migrationError: String? = null
    ) : PinVerificationResult()

    data class IncorrectPin(
        val failedAttempts: Int,
        val lockoutDurationMs: Long,
        val remainingLockoutMs: Long
    ) : PinVerificationResult()

    data class LockedOut(
        val remainingLockoutMs: Long,
        val failedAttempts: Int
    ) : PinVerificationResult()

    data object NoPinSet : PinVerificationResult()
    data object CorruptedRecord : PinVerificationResult()
}

sealed class PinUpdateResult {
    data object Success : PinUpdateResult()
    data class InvalidInput(val reason: String) : PinUpdateResult()
    data class VerificationFailed(val verificationResult: PinVerificationResult) : PinUpdateResult()
    data class StorageError(val reason: String) : PinUpdateResult()
}

data class VersionedPinRecord(
    val version: Int,
    val algorithm: String,
    val iterations: Int,
    val salt: ByteArray,
    val hash: ByteArray
) {
    fun encode(): String {
        val encoder = Base64.getEncoder()
        return listOf(
            "v$version",
            algorithm,
            iterations.toString(),
            encoder.encodeToString(salt),
            encoder.encodeToString(hash)
        ).joinToString(FIELD_DELIMITER)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VersionedPinRecord) return false
        return version == other.version &&
            algorithm == other.algorithm &&
            iterations == other.iterations &&
            salt.contentEquals(other.salt) &&
            hash.contentEquals(other.hash)
    }

    override fun hashCode(): Int {
        var result = version
        result = 31 * result + algorithm.hashCode()
        result = 31 * result + iterations
        result = 31 * result + salt.contentHashCode()
        result = 31 * result + hash.contentHashCode()
        return result
    }

    companion object {
        private const val FIELD_DELIMITER = "|"
        const val CURRENT_VERSION = 2
        const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
        const val MIN_SALT_BYTES = 16
        const val EXPECTED_HASH_BYTES = 32
        const val MIN_ITERATIONS = 100_000
        const val MAX_ITERATIONS = 5_000_000

        fun parse(raw: String?): VersionedPinRecord? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split(FIELD_DELIMITER)
            if (parts.size != 5) return null

            val versionToken = parts[0]
            if (!versionToken.startsWith("v")) return null
            val version = versionToken.removePrefix("v").toIntOrNull() ?: return null
            if (version != CURRENT_VERSION) return null

            val algorithm = parts[1]
            if (algorithm != KDF_ALGORITHM) return null

            val iterations = parts[2].toIntOrNull() ?: return null
            if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return null

            val decoder = Base64.getDecoder()
            val salt = runCatching { decoder.decode(parts[3]) }.getOrNull() ?: return null
            if (salt.size < MIN_SALT_BYTES) return null

            val hash = runCatching { decoder.decode(parts[4]) }.getOrNull() ?: return null
            if (hash.size != EXPECTED_HASH_BYTES) return null

            return VersionedPinRecord(
                version = version,
                algorithm = algorithm,
                iterations = iterations,
                salt = salt,
                hash = hash
            )
        }
    }
}

class AppLockManager internal constructor(
    private val store: LockPreferencesStore,
    private val timeSource: LockTimeSource,
    private val pbkdf2Iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
    private val secureRandom: SecureRandom = SecureRandom()
) {
    constructor(context: Context) : this(
        store = SharedPreferencesLockStore(context.applicationContext),
        timeSource = AndroidLockTimeSource(context.applicationContext)
    )

    private val stateLock = Any()

    private val _isAppLockEnabled = MutableStateFlow(store.getBoolean(KEY_APP_LOCK_ENABLED, false))
    val isAppLockEnabled = _isAppLockEnabled.asStateFlow()

    private val _isBiometricEnabled = MutableStateFlow(store.getBoolean(KEY_BIOMETRIC_ENABLED, true))
    val isBiometricEnabled = _isBiometricEnabled.asStateFlow()

    private val _hasPinSet = MutableStateFlow(hasStoredPinRecord())
    val hasPinSet = _hasPinSet.asStateFlow()

    private val _isAppLocked = MutableStateFlow(store.getBoolean(KEY_APP_LOCK_ENABLED, false))
    val isAppLocked = _isAppLocked.asStateFlow()

    private val _isVaultLockEnabled = MutableStateFlow(store.getBoolean(KEY_VAULT_LOCK_ENABLED, false))
    val isVaultLockEnabled = _isVaultLockEnabled.asStateFlow()

    private val _isVaultLocked = MutableStateFlow(store.getBoolean(KEY_VAULT_LOCK_ENABLED, false))
    val isVaultLocked = _isVaultLocked.asStateFlow()

    private val _lockoutState = MutableStateFlow(computeCurrentLockoutState())
    val lockoutState = _lockoutState.asStateFlow()

    /**
     * Creates a new PIN when none is configured yet.
     * Refuses to silently overwrite an existing PIN; callers must use [changePin] / [changePinAsync].
     */
    fun setPin(pin: String): Boolean {
        return createInitialPin(pin) is PinUpdateResult.Success
    }

    suspend fun setPinAsync(pin: String): PinUpdateResult = withContext(Dispatchers.Default) {
        createInitialPin(pin)
    }

    fun createInitialPin(pin: String): PinUpdateResult {
        val clean = pin.trim()
        if (!isValidPinLength(clean)) {
            return PinUpdateResult.InvalidInput("PIN must be between $MIN_PIN_LENGTH and $MAX_PIN_LENGTH characters.")
        }
        synchronized(stateLock) {
            if (hasStoredPinRecord()) {
                return PinUpdateResult.VerificationFailed(PinVerificationResult.IncorrectPin(0, 0L, 0L))
            }
            val record = deriveNewRecord(clean)
            val encoded = record.encode()
            if (!store.putStringAtomic(KEY_PIN_RECORD_V2, encoded)) {
                return PinUpdateResult.StorageError("Unable to persist PIN securely.")
            }
            val readBack = VersionedPinRecord.parse(store.getString(KEY_PIN_RECORD_V2))
            if (readBack == null || !verifyAgainstV2Record(clean, readBack)) {
                store.removeKeyAtomic(KEY_PIN_RECORD_V2)
                return PinUpdateResult.StorageError("PIN verification read-back failed.")
            }
            store.clearLockoutStateAtomic()
            _hasPinSet.value = true
            _lockoutState.value = PinLockoutState()
            return PinUpdateResult.Success
        }
    }

    /**
     * Changes an existing PIN only after verifying [currentPin] (including progressive lockout
     * and safe legacy migration handling if needed).
     */
    fun changePin(currentPin: String, newPin: String): PinUpdateResult {
        val cleanNew = newPin.trim()
        if (!isValidPinLength(cleanNew)) {
            return PinUpdateResult.InvalidInput("PIN must be between $MIN_PIN_LENGTH and $MAX_PIN_LENGTH characters.")
        }
        synchronized(stateLock) {
            if (!hasStoredPinRecord()) {
                return createInitialPin(cleanNew)
            }
            val verification = verifyPinInternal(currentPin)
            if (verification !is PinVerificationResult.Success) {
                return PinUpdateResult.VerificationFailed(verification)
            }
            return overwriteVerifiedPinLocked(cleanNew)
        }
    }

    suspend fun changePinAsync(currentPin: String, newPin: String): PinUpdateResult =
        withContext(Dispatchers.Default) {
            changePin(currentPin, newPin)
        }

    /**
     * Replaces the PIN only after caller has completed OS biometric/device-credential verification
     * and is not currently locked out.
     */
    suspend fun replacePinAfterBiometricAuthAsync(newPin: String): PinUpdateResult =
        withContext(Dispatchers.Default) {
            val cleanNew = newPin.trim()
            if (!isValidPinLength(cleanNew)) {
                return@withContext PinUpdateResult.InvalidInput(
                    "PIN must be between $MIN_PIN_LENGTH and $MAX_PIN_LENGTH characters."
                )
            }
            synchronized(stateLock) {
                val lockout = computeCurrentLockoutStateLocked()
                if (lockout.isLockedOut) {
                    return@synchronized PinUpdateResult.VerificationFailed(
                        PinVerificationResult.LockedOut(lockout.remainingLockoutMs, lockout.failedAttempts)
                    )
                }
                overwriteVerifiedPinLocked(cleanNew)
            }
        }

    fun verifyPin(pin: String): Boolean {
        return verifyPinDetailed(pin) is PinVerificationResult.Success
    }

    suspend fun verifyPinAsync(pin: String): PinVerificationResult =
        withContext(Dispatchers.Default) {
            verifyPinDetailed(pin)
        }

    fun verifyPinDetailed(pin: String): PinVerificationResult {
        synchronized(stateLock) {
            return verifyPinInternal(pin)
        }
    }

    fun refreshLockoutState(): PinLockoutState {
        synchronized(stateLock) {
            val state = computeCurrentLockoutStateLocked()
            _lockoutState.value = state
            return state
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        synchronized(stateLock) {
            if (enabled && !_hasPinSet.value) return
            if (!enabled && _isAppLockEnabled.value) return
            store.putBooleanAtomic(KEY_APP_LOCK_ENABLED, enabled)
            _isAppLockEnabled.value = enabled
            if (!enabled) {
                _isAppLocked.value = false
            }
        }
    }

    fun disableAppLockWithPin(pin: String): PinVerificationResult {
        synchronized(stateLock) {
            val result = verifyPinInternal(pin)
            if (result is PinVerificationResult.Success) {
                if (store.putBooleanAtomic(KEY_APP_LOCK_ENABLED, false)) {
                    _isAppLockEnabled.value = false
                    _isAppLocked.value = false
                }
            }
            return result
        }
    }

    suspend fun disableAppLockWithPinAsync(pin: String): PinVerificationResult =
        withContext(Dispatchers.Default) {
            disableAppLockWithPin(pin)
        }

    fun disableAppLockAfterBiometricAuth(): Boolean {
        synchronized(stateLock) {
            if (!_isBiometricEnabled.value) return false
            if (computeCurrentLockoutStateLocked().isLockedOut) return false
            if (!store.putBooleanAtomic(KEY_APP_LOCK_ENABLED, false)) return false
            _isAppLockEnabled.value = false
            _isAppLocked.value = false
            return true
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        synchronized(stateLock) {
            store.putBooleanAtomic(KEY_BIOMETRIC_ENABLED, enabled)
            _isBiometricEnabled.value = enabled
        }
    }

    fun setVaultLockEnabled(enabled: Boolean) {
        synchronized(stateLock) {
            if (enabled && !_hasPinSet.value) return
            if (!enabled && _isVaultLockEnabled.value) return
            store.putBooleanAtomic(KEY_VAULT_LOCK_ENABLED, enabled)
            _isVaultLockEnabled.value = enabled
            if (!enabled) {
                _isVaultLocked.value = false
            }
        }
    }

    fun disableVaultLockWithPin(pin: String): PinVerificationResult {
        synchronized(stateLock) {
            val result = verifyPinInternal(pin)
            if (result is PinVerificationResult.Success) {
                if (store.putBooleanAtomic(KEY_VAULT_LOCK_ENABLED, false)) {
                    _isVaultLockEnabled.value = false
                    _isVaultLocked.value = false
                }
            }
            return result
        }
    }

    suspend fun disableVaultLockWithPinAsync(pin: String): PinVerificationResult =
        withContext(Dispatchers.Default) {
            disableVaultLockWithPin(pin)
        }

    fun disableVaultLockAfterBiometricAuth(): Boolean {
        synchronized(stateLock) {
            if (!_isBiometricEnabled.value) return false
            if (computeCurrentLockoutStateLocked().isLockedOut) return false
            if (!store.putBooleanAtomic(KEY_VAULT_LOCK_ENABLED, false)) return false
            _isVaultLockEnabled.value = false
            _isVaultLocked.value = false
            return true
        }
    }

    fun unlockApp() {
        _isAppLocked.value = false
    }

    fun lockApp() {
        if (_isAppLockEnabled.value) {
            _isAppLocked.value = true
        }
        if (_isVaultLockEnabled.value) {
            _isVaultLocked.value = true
        }
    }

    fun unlockVault() {
        _isVaultLocked.value = false
    }

    fun lockVault() {
        _isVaultLocked.value = true
    }

    fun clearLockData() {
        synchronized(stateLock) {
            store.clearAllAtomic()
            _isAppLockEnabled.value = false
            _isBiometricEnabled.value = true
            _hasPinSet.value = false
            _isAppLocked.value = false
            _isVaultLockEnabled.value = false
            _isVaultLocked.value = false
            _lockoutState.value = PinLockoutState()
        }
    }

    private fun overwriteVerifiedPinLocked(cleanNew: String): PinUpdateResult {
        val previousV2 = store.getString(KEY_PIN_RECORD_V2)
        val record = deriveNewRecord(cleanNew)
        if (!store.putStringAtomic(KEY_PIN_RECORD_V2, record.encode())) {
            return PinUpdateResult.StorageError("Unable to save updated PIN.")
        }
        val readBack = VersionedPinRecord.parse(store.getString(KEY_PIN_RECORD_V2))
        if (readBack == null || !verifyAgainstV2Record(cleanNew, readBack)) {
            if (previousV2 != null) {
                store.putStringAtomic(KEY_PIN_RECORD_V2, previousV2)
            } else {
                store.removeKeyAtomic(KEY_PIN_RECORD_V2)
            }
            return PinUpdateResult.StorageError("Updated PIN failed verification check; previous PIN preserved.")
        }
        store.removeKeyAtomic(KEY_PIN_HASH)
        store.clearLockoutStateAtomic()
        _hasPinSet.value = true
        _lockoutState.value = PinLockoutState()
        return PinUpdateResult.Success
    }

    private fun verifyPinInternal(pin: String): PinVerificationResult {
        val currentLockout = computeCurrentLockoutStateLocked()
        _lockoutState.value = currentLockout
        if (currentLockout.isLockedOut) {
            return PinVerificationResult.LockedOut(
                remainingLockoutMs = currentLockout.remainingLockoutMs,
                failedAttempts = currentLockout.failedAttempts
            )
        }

        val rawV2 = store.getString(KEY_PIN_RECORD_V2)
        val rawLegacy = store.getString(KEY_PIN_HASH)

        if (rawV2.isNullOrBlank() && rawLegacy.isNullOrBlank()) {
            _hasPinSet.value = false
            return PinVerificationResult.NoPinSet
        }

        val cleanPin = pin.trim()

        // Prefer v2 record if present and valid
        if (!rawV2.isNullOrBlank()) {
            val parsedV2 = VersionedPinRecord.parse(rawV2)
            if (parsedV2 != null) {
                if (cleanPin.isEmpty() || !verifyAgainstV2Record(cleanPin, parsedV2)) {
                    return recordFailedAttemptLocked()
                }
                // Clean up leftover legacy hash if an earlier migration was interrupted after v2 commit
                if (!rawLegacy.isNullOrBlank()) {
                    store.removeKeyAtomic(KEY_PIN_HASH)
                }
                clearFailedAttemptsLocked()
                return PinVerificationResult.Success(migratedFromLegacy = false)
            }
            // If v2 is corrupted and no valid legacy hash exists, fail safely without deleting record
            if (rawLegacy.isNullOrBlank()) {
                return PinVerificationResult.CorruptedRecord
            }
        }

        // Legacy SHA-256 verification + safe migration path
        val legacyBytes = parseLegacySha256Hex(rawLegacy) ?: return PinVerificationResult.CorruptedRecord
        if (cleanPin.isEmpty() || !verifyAgainstLegacyBytes(cleanPin, legacyBytes)) {
            return recordFailedAttemptLocked()
        }

        // Legacy PIN verified: safely migrate to PBKDF2-HMAC-SHA256
        val migrationOutcome = migrateLegacyPinLocked(cleanPin, existingCorruptV2 = !rawV2.isNullOrBlank())
        clearFailedAttemptsLocked()
        return when (migrationOutcome) {
            is MigrationOutcome.Success -> PinVerificationResult.Success(migratedFromLegacy = true)
            is MigrationOutcome.Failed -> PinVerificationResult.Success(
                migratedFromLegacy = false,
                migrationError = migrationOutcome.reason
            )
        }
    }

    private sealed class MigrationOutcome {
        data object Success : MigrationOutcome()
        data class Failed(val reason: String) : MigrationOutcome()
    }

    private fun migrateLegacyPinLocked(cleanPin: String, existingCorruptV2: Boolean): MigrationOutcome {
        val newRecord = deriveNewRecord(cleanPin)
        val encoded = newRecord.encode()

        if (!store.putStringAtomic(KEY_PIN_RECORD_V2, encoded)) {
            return MigrationOutcome.Failed("Could not store upgraded PIN record; legacy PIN preserved.")
        }

        val readBack = VersionedPinRecord.parse(store.getString(KEY_PIN_RECORD_V2))
        if (readBack == null || !verifyAgainstV2Record(cleanPin, readBack)) {
            if (!existingCorruptV2) {
                store.removeKeyAtomic(KEY_PIN_RECORD_V2)
            }
            return MigrationOutcome.Failed("Upgraded PIN verification failed; legacy PIN preserved.")
        }

        if (!store.removeKeyAtomic(KEY_PIN_HASH)) {
            // v2 is already verified and valid; legacy cleanup can be retried on next unlock
            return MigrationOutcome.Failed("Upgraded PIN saved, but legacy key cleanup failed.")
        }
        return MigrationOutcome.Success
    }

    private fun recordFailedAttemptLocked(): PinVerificationResult.IncorrectPin {
        val prevAttempts = store.getInt(KEY_FAILED_ATTEMPTS, 0).coerceIn(0, MAX_STORED_ATTEMPTS)
        val newAttempts = (prevAttempts + 1).coerceAtMost(MAX_STORED_ATTEMPTS)
        val lockoutDuration = lockoutDurationForAttempts(newAttempts)

        val monoNow = timeSource.monotonicTimeMs().coerceAtLeast(0L)
        val wallNow = timeSource.wallTimeMs().coerceAtLeast(0L)
        val bootCount = timeSource.bootCount()

        val monoDeadline = if (lockoutDuration > 0L) safeAdd(monoNow, lockoutDuration) else 0L
        val wallDeadline = if (lockoutDuration > 0L) safeAdd(wallNow, lockoutDuration) else 0L

        store.writeLockoutStateAtomic(
            failedAttempts = newAttempts,
            durationMs = lockoutDuration,
            startMonoMs = if (lockoutDuration > 0L) monoNow else 0L,
            monoDeadlineMs = monoDeadline,
            startWallMs = if (lockoutDuration > 0L) wallNow else 0L,
            wallDeadlineMs = wallDeadline,
            bootCount = bootCount
        )

        val nextState = PinLockoutState(
            failedAttempts = newAttempts,
            isLockedOut = lockoutDuration > 0L,
            remainingLockoutMs = lockoutDuration
        )
        _lockoutState.value = nextState
        return PinVerificationResult.IncorrectPin(
            failedAttempts = newAttempts,
            lockoutDurationMs = lockoutDuration,
            remainingLockoutMs = lockoutDuration
        )
    }

    private fun clearFailedAttemptsLocked() {
        store.clearLockoutStateAtomic()
        _lockoutState.value = PinLockoutState()
    }

    private fun computeCurrentLockoutState(): PinLockoutState {
        synchronized(stateLock) {
            return computeCurrentLockoutStateLocked()
        }
    }

    private fun computeCurrentLockoutStateLocked(): PinLockoutState {
        val attempts = store.getInt(KEY_FAILED_ATTEMPTS, 0).coerceIn(0, MAX_STORED_ATTEMPTS)
        val durationMs = store.getLong(KEY_LOCKOUT_DURATION_MS, 0L).coerceIn(0L, MAX_LOCKOUT_MS)
        if (attempts == 0 || durationMs <= 0L) {
            return PinLockoutState(failedAttempts = attempts, isLockedOut = false, remainingLockoutMs = 0L)
        }

        val monoNow = timeSource.monotonicTimeMs().coerceAtLeast(0L)
        val wallNow = timeSource.wallTimeMs().coerceAtLeast(0L)
        val currentBootCount = timeSource.bootCount()

        val storedBootCount = store.getInt(KEY_LOCKOUT_BOOT_COUNT, -1)
        val startMono = store.getLong(KEY_LOCKOUT_START_MONO_MS, 0L)
        val monoDeadline = store.getLong(KEY_LOCKOUT_MONO_DEADLINE_MS, 0L)
        val startWall = store.getLong(KEY_LOCKOUT_START_WALL_MS, 0L)
        val wallDeadline = store.getLong(KEY_LOCKOUT_WALL_DEADLINE_MS, 0L)

        val sameBoot = when {
            storedBootCount >= 0 && currentBootCount >= 0 -> storedBootCount == currentBootCount && monoNow >= startMono
            else -> startMono > 0L && monoNow >= startMono
        }

        val remainingMs: Long = if (sameBoot && monoDeadline >= startMono) {
            safeSub(monoDeadline, monoNow).coerceAtMost(durationMs)
        } else {
            // Cross-reboot path: use wall clock bounded to [0, durationMs] and re-anchor monotonic clock.
            // If wall clock was rewound backwards before lockout start, re-apply full remaining duration.
            val crossBootRemaining = when {
                startWall > 0L && wallNow < startWall -> durationMs
                wallDeadline > 0L -> safeSub(wallDeadline, wallNow).coerceAtMost(durationMs)
                else -> 0L
            }
            if (crossBootRemaining > 0L) {
                store.writeLockoutStateAtomic(
                    failedAttempts = attempts,
                    durationMs = crossBootRemaining,
                    startMonoMs = monoNow,
                    monoDeadlineMs = safeAdd(monoNow, crossBootRemaining),
                    startWallMs = wallNow,
                    wallDeadlineMs = safeAdd(wallNow, crossBootRemaining),
                    bootCount = currentBootCount
                )
            }
            crossBootRemaining
        }

        return PinLockoutState(
            failedAttempts = attempts,
            isLockedOut = remainingMs > 0L,
            remainingLockoutMs = remainingMs
        )
    }

    private fun hasStoredPinRecord(): Boolean {
        return !store.getString(KEY_PIN_RECORD_V2).isNullOrBlank() ||
            !store.getString(KEY_PIN_HASH).isNullOrBlank()
    }

    private fun deriveNewRecord(cleanPin: String): VersionedPinRecord {
        val salt = ByteArray(SALT_BYTES)
        secureRandom.nextBytes(salt)
        val hash = pbkdf2(cleanPin, salt, pbkdf2Iterations, DERIVED_KEY_BITS)
        return VersionedPinRecord(
            version = VersionedPinRecord.CURRENT_VERSION,
            algorithm = VersionedPinRecord.KDF_ALGORITHM,
            iterations = pbkdf2Iterations,
            salt = salt,
            hash = hash
        )
    }

    private fun verifyAgainstV2Record(cleanPin: String, record: VersionedPinRecord): Boolean {
        val candidate = pbkdf2(cleanPin, record.salt, record.iterations, record.hash.size * 8)
        return try {
            MessageDigest.isEqual(candidate, record.hash)
        } finally {
            candidate.fill(0)
        }
    }

    private fun verifyAgainstLegacyBytes(cleanPin: String, storedDigest: ByteArray): Boolean {
        val pinBytes = cleanPin.toByteArray(Charsets.UTF_8)
        val candidate = try {
            MessageDigest.getInstance("SHA-256").digest(pinBytes)
        } finally {
            pinBytes.fill(0)
        }
        return try {
            MessageDigest.isEqual(candidate, storedDigest)
        } finally {
            candidate.fill(0)
        }
    }

    private fun pbkdf2(cleanPin: String, salt: ByteArray, iterations: Int, keyBits: Int): ByteArray {
        val chars = cleanPin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, keyBits)
        return try {
            SecretKeyFactory.getInstance(VersionedPinRecord.KDF_ALGORITHM)
                .generateSecret(spec)
                .encoded
        } finally {
            chars.fill('\u0000')
            spec.clearPassword()
        }
    }

    private fun parseLegacySha256Hex(hex: String?): ByteArray? {
        if (hex.isNullOrBlank() || hex.length != 64) return null
        val out = ByteArray(32)
        for (i in 0 until 32) {
            val hi = hex[i * 2].digitToIntOrNull(16) ?: return null
            val lo = hex[i * 2 + 1].digitToIntOrNull(16) ?: return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun isValidPinLength(cleanPin: String): Boolean {
        return cleanPin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH
    }

    companion object {
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 64
        const val DEFAULT_PBKDF2_ITERATIONS = 600_000
        const val SALT_BYTES = 32
        const val DERIVED_KEY_BITS = 256
        const val MAX_LOCKOUT_MS = 15L * 60L * 1000L // 15-minute maximum cap
        private const val MAX_STORED_ATTEMPTS = 10_000

        internal const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        internal const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        internal const val KEY_VAULT_LOCK_ENABLED = "vault_lock_enabled"
        internal const val KEY_PIN_HASH = "pin_hash"
        internal const val KEY_PIN_RECORD_V2 = "pin_record_v2"
        internal const val KEY_FAILED_ATTEMPTS = "pin_failed_attempts"
        internal const val KEY_LOCKOUT_DURATION_MS = "pin_lockout_duration_ms"
        internal const val KEY_LOCKOUT_START_MONO_MS = "pin_lockout_start_mono_ms"
        internal const val KEY_LOCKOUT_MONO_DEADLINE_MS = "pin_lockout_mono_deadline_ms"
        internal const val KEY_LOCKOUT_START_WALL_MS = "pin_lockout_start_wall_ms"
        internal const val KEY_LOCKOUT_WALL_DEADLINE_MS = "pin_lockout_wall_deadline_ms"
        internal const val KEY_LOCKOUT_BOOT_COUNT = "pin_lockout_boot_count"

        /**
         * Progressive cooldown schedule:
         * - Attempts 1..3: 0s (typo tolerance)
         * - Attempt 4: 15s
         * - Attempt 5: 30s
         * - Attempt 6: 60s (1m)
         * - Attempt 7: 120s (2m)
         * - Attempt 8: 300s (5m)
         * - Attempt 9+: 900s (15m cap; avoids permanent owner lockout)
         */
        fun lockoutDurationForAttempts(attempts: Int): Long = when {
            attempts <= 3 -> 0L
            attempts == 4 -> 15_000L
            attempts == 5 -> 30_000L
            attempts == 6 -> 60_000L
            attempts == 7 -> 120_000L
            attempts == 8 -> 300_000L
            else -> MAX_LOCKOUT_MS
        }

        internal fun safeAdd(a: Long, b: Long): Long {
            if (b <= 0L) return a
            return if (a > Long.MAX_VALUE - b) Long.MAX_VALUE else a + b
        }

        internal fun safeSub(a: Long, b: Long): Long {
            return if (a <= b) 0L else a - b
        }
    }
}
