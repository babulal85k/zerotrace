package com.connect.chat

import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.LockPreferencesStore
import com.connect.chat.data.local.LockTimeSource
import com.connect.chat.data.local.PinUpdateResult
import com.connect.chat.data.local.PinVerificationResult
import com.connect.chat.data.local.VersionedPinRecord
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.system.measureTimeMillis

class AppLockManagerTest {

    private class FakeTimeSource(
        var monoMs: Long = 10_000L,
        var wallMs: Long = 1_765_000_000_000L,
        var boot: Int = 1
    ) : LockTimeSource {
        override fun monotonicTimeMs(): Long = monoMs
        override fun wallTimeMs(): Long = wallMs
        override fun bootCount(): Int = boot

        fun advanceMs(deltaMs: Long) {
            monoMs += deltaMs
            wallMs += deltaMs
        }

        fun simulateReboot(newWallMs: Long = wallMs + 5_000L, newMonoMs: Long = 1_000L) {
            boot += 1
            monoMs = newMonoMs
            wallMs = newWallMs
        }
    }

    private class FakeLockPreferencesStore : LockPreferencesStore {
        val data = LinkedHashMap<String, Any>()
        var failNextPutStringKey: String? = null
        var corruptReadBackAfterPutKey: String? = null
        private var armedReadBackCorruptionKey: String? = null
        var failNextRemoveKey: String? = null

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            data[key] as? Boolean ?: defaultValue

        override fun getInt(key: String, defaultValue: Int): Int =
            data[key] as? Int ?: defaultValue

        override fun getLong(key: String, defaultValue: Long): Long =
            data[key] as? Long ?: defaultValue

        override fun getString(key: String): String? {
            if (armedReadBackCorruptionKey == key) {
                armedReadBackCorruptionKey = null
                return "corrupted_payload_readback"
            }
            return data[key] as? String
        }

        override fun putBooleanAtomic(key: String, value: Boolean): Boolean {
            data[key] = value
            return true
        }

        override fun putStringAtomic(key: String, value: String): Boolean {
            if (failNextPutStringKey == key) {
                failNextPutStringKey = null
                return false
            }
            data[key] = value
            if (corruptReadBackAfterPutKey == key) {
                corruptReadBackAfterPutKey = null
                armedReadBackCorruptionKey = key
            }
            return true
        }

        override fun removeKeyAtomic(key: String): Boolean {
            if (failNextRemoveKey == key) {
                failNextRemoveKey = null
                return false
            }
            data.remove(key)
            return true
        }

        override fun writeLockoutStateAtomic(
            failedAttempts: Int,
            durationMs: Long,
            startMonoMs: Long,
            monoDeadlineMs: Long,
            startWallMs: Long,
            wallDeadlineMs: Long,
            bootCount: Int
        ): Boolean {
            data[AppLockManager.KEY_FAILED_ATTEMPTS] = failedAttempts
            data[AppLockManager.KEY_LOCKOUT_DURATION_MS] = durationMs
            data[AppLockManager.KEY_LOCKOUT_START_MONO_MS] = startMonoMs
            data[AppLockManager.KEY_LOCKOUT_MONO_DEADLINE_MS] = monoDeadlineMs
            data[AppLockManager.KEY_LOCKOUT_START_WALL_MS] = startWallMs
            data[AppLockManager.KEY_LOCKOUT_WALL_DEADLINE_MS] = wallDeadlineMs
            data[AppLockManager.KEY_LOCKOUT_BOOT_COUNT] = bootCount
            return true
        }

        override fun clearLockoutStateAtomic(): Boolean {
            data.remove(AppLockManager.KEY_FAILED_ATTEMPTS)
            data.remove(AppLockManager.KEY_LOCKOUT_DURATION_MS)
            data.remove(AppLockManager.KEY_LOCKOUT_START_MONO_MS)
            data.remove(AppLockManager.KEY_LOCKOUT_MONO_DEADLINE_MS)
            data.remove(AppLockManager.KEY_LOCKOUT_START_WALL_MS)
            data.remove(AppLockManager.KEY_LOCKOUT_WALL_DEADLINE_MS)
            data.remove(AppLockManager.KEY_LOCKOUT_BOOT_COUNT)
            return true
        }

        override fun clearAllAtomic(): Boolean {
            data.clear()
            return true
        }
    }

    private fun legacySha256Hex(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(pin.trim().toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun newManager(
        store: FakeLockPreferencesStore = FakeLockPreferencesStore(),
        timeSource: FakeTimeSource = FakeTimeSource(),
        iterations: Int = AppLockManager.DEFAULT_PBKDF2_ITERATIONS
    ): AppLockManager = AppLockManager(store = store, timeSource = timeSource, pbkdf2Iterations = iterations)

    @Test
    fun `1 and 2 - new PIN creation and correct verification with 600k PBKDF2`() {
        val store = FakeLockPreferencesStore()
        val manager = newManager(store = store)

        assertFalse(manager.hasPinSet.value)
        val createElapsedMs = measureTimeMillis {
            assertTrue(manager.setPin("482910"))
        }
        assertTrue(manager.hasPinSet.value)

        val verifyElapsedMs = measureTimeMillis {
            assertTrue(manager.verifyPin("482910"))
        }
        println("BENCHMARK: 600k PBKDF2 setPin=${createElapsedMs}ms, verifyPin=${verifyElapsedMs}ms")

        val rawRecord = store.getString(AppLockManager.KEY_PIN_RECORD_V2)
        val parsed = VersionedPinRecord.parse(rawRecord)
        assertNotNull(parsed)
        assertEquals(VersionedPinRecord.CURRENT_VERSION, parsed!!.version)
        assertEquals(VersionedPinRecord.KDF_ALGORITHM, parsed.algorithm)
        assertEquals(600_000, parsed.iterations)
        assertEquals(32, parsed.salt.size)
        assertEquals(32, parsed.hash.size)
    }

    @Test
    fun `3 - incorrect PIN verification fails and does not unlock`() {
        val store = FakeLockPreferencesStore()
        val manager = newManager(store = store, iterations = 100_000)
        assertTrue(manager.setPin("1357"))

        val result = manager.verifyPinDetailed("9999")
        assertTrue(result is PinVerificationResult.IncorrectPin)
        assertFalse(manager.verifyPin("0000"))
    }

    @Test
    fun `4 - unique salt generation for separate PIN records even with same PIN`() {
        val storeA = FakeLockPreferencesStore()
        val storeB = FakeLockPreferencesStore()
        val managerA = newManager(store = storeA, iterations = 100_000)
        val managerB = newManager(store = storeB, iterations = 100_000)

        assertTrue(managerA.setPin("2468"))
        assertTrue(managerB.setPin("2468"))

        val recA = VersionedPinRecord.parse(storeA.getString(AppLockManager.KEY_PIN_RECORD_V2))!!
        val recB = VersionedPinRecord.parse(storeB.getString(AppLockManager.KEY_PIN_RECORD_V2))!!

        assertFalse(recA.salt.contentEquals(recB.salt))
        assertFalse(recA.hash.contentEquals(recB.hash))
        assertNotEquals(recA.encode(), recB.encode())
    }

    @Test
    fun `5 - hash verification independently matches PBKDF2WithHmacSHA256 salt and iteration count`() {
        val store = FakeLockPreferencesStore()
        val manager = newManager(store = store, iterations = AppLockManager.DEFAULT_PBKDF2_ITERATIONS)
        assertTrue(manager.setPin("774411"))

        val record = VersionedPinRecord.parse(store.getString(AppLockManager.KEY_PIN_RECORD_V2))!!
        val spec = PBEKeySpec("774411".toCharArray(), record.salt, record.iterations, 256)
        val expected = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        assertArrayEquals(expected, record.hash)
        assertEquals(600_000, record.iterations)
    }

    @Test
    fun `6 - legacy SHA-256 PIN migrates safely after correct verification`() {
        val store = FakeLockPreferencesStore()
        val legacyHash = legacySha256Hex("5588")
        store.putStringAtomic(AppLockManager.KEY_PIN_HASH, legacyHash)
        store.putBooleanAtomic(AppLockManager.KEY_APP_LOCK_ENABLED, true)

        val manager = newManager(store = store, iterations = 100_000)
        assertTrue(manager.hasPinSet.value)

        val result = manager.verifyPinDetailed("5588")
        assertEquals(PinVerificationResult.Success(migratedFromLegacy = true), result)

        assertNull(store.getString(AppLockManager.KEY_PIN_HASH))
        val v2 = VersionedPinRecord.parse(store.getString(AppLockManager.KEY_PIN_RECORD_V2))
        assertNotNull(v2)

        // Subsequent unlock works using the migrated v2 record
        assertTrue(manager.verifyPin("5588"))
        assertFalse(manager.verifyPin("5589"))
    }

    @Test
    fun `7 - legacy PIN remains unchanged after incorrect verification`() {
        val store = FakeLockPreferencesStore()
        val legacyHash = legacySha256Hex("4321")
        store.putStringAtomic(AppLockManager.KEY_PIN_HASH, legacyHash)

        val manager = newManager(store = store, iterations = 100_000)
        val result = manager.verifyPinDetailed("1111")

        assertTrue(result is PinVerificationResult.IncorrectPin)
        assertEquals(legacyHash, store.getString(AppLockManager.KEY_PIN_HASH))
        assertNull(store.getString(AppLockManager.KEY_PIN_RECORD_V2))
    }

    @Test
    fun `8 - migration failure preserves legacy record and reports recoverable error`() {
        val store = FakeLockPreferencesStore()
        val legacyHash = legacySha256Hex("9090")
        store.putStringAtomic(AppLockManager.KEY_PIN_HASH, legacyHash)

        val manager = newManager(store = store, iterations = 100_000)

        // Case A: atomic write failure
        store.failNextPutStringKey = AppLockManager.KEY_PIN_RECORD_V2
        val writeFailResult = manager.verifyPinDetailed("9090")
        assertTrue(writeFailResult is PinVerificationResult.Success)
        val successA = writeFailResult as PinVerificationResult.Success
        assertFalse(successA.migratedFromLegacy)
        assertNotNull(successA.migrationError)
        assertEquals(legacyHash, store.getString(AppLockManager.KEY_PIN_HASH))
        assertNull(store.getString(AppLockManager.KEY_PIN_RECORD_V2))

        // Case B: read-back verification failure rolls back partial v2 and keeps legacy
        store.corruptReadBackAfterPutKey = AppLockManager.KEY_PIN_RECORD_V2
        val readBackFailResult = manager.verifyPinDetailed("9090")
        assertTrue(readBackFailResult is PinVerificationResult.Success)
        val successB = readBackFailResult as PinVerificationResult.Success
        assertFalse(successB.migratedFromLegacy)
        assertNotNull(successB.migrationError)
        assertEquals(legacyHash, store.getString(AppLockManager.KEY_PIN_HASH))
        assertNull(store.getString(AppLockManager.KEY_PIN_RECORD_V2))

        // Subsequent normal unlock completes migration cleanly
        val recoveryResult = manager.verifyPinDetailed("9090")
        assertEquals(PinVerificationResult.Success(migratedFromLegacy = true), recoveryResult)
        assertNull(store.getString(AppLockManager.KEY_PIN_HASH))
        assertNotNull(VersionedPinRecord.parse(store.getString(AppLockManager.KEY_PIN_RECORD_V2)))
    }

    @Test
    fun `9 - corrupted or unsupported records fail safely without crashing or bypassing`() {
        val invalidPayloads = listOf(
            "garbage",
            "v1|PBKDF2WithHmacSHA256|600000|AAAA|BBBB",
            "v99|PBKDF2WithHmacSHA256|600000|${Base64.getEncoder().encodeToString(ByteArray(32))}|${Base64.getEncoder().encodeToString(ByteArray(32))}",
            "v2|SHA-256|600000|${Base64.getEncoder().encodeToString(ByteArray(32))}|${Base64.getEncoder().encodeToString(ByteArray(32))}",
            "v2|PBKDF2WithHmacSHA256|1000|${Base64.getEncoder().encodeToString(ByteArray(32))}|${Base64.getEncoder().encodeToString(ByteArray(32))}",
            "v2|PBKDF2WithHmacSHA256|notanumber|${Base64.getEncoder().encodeToString(ByteArray(32))}|${Base64.getEncoder().encodeToString(ByteArray(32))}",
            "v2|PBKDF2WithHmacSHA256|600000|!!!bad_base64!!!|${Base64.getEncoder().encodeToString(ByteArray(32))}",
            "v2|PBKDF2WithHmacSHA256|600000|${Base64.getEncoder().encodeToString(ByteArray(4))}|${Base64.getEncoder().encodeToString(ByteArray(32))}",
            "v2|PBKDF2WithHmacSHA256|600000|${Base64.getEncoder().encodeToString(ByteArray(32))}|${Base64.getEncoder().encodeToString(ByteArray(16))}"
        )

        invalidPayloads.forEach { payload ->
            assertNull("Expected null parse for $payload", VersionedPinRecord.parse(payload))
            val store = FakeLockPreferencesStore()
            store.putStringAtomic(AppLockManager.KEY_PIN_RECORD_V2, payload)
            val manager = newManager(store = store, iterations = 100_000)

            assertTrue(manager.hasPinSet.value)
            assertEquals(PinVerificationResult.CorruptedRecord, manager.verifyPinDetailed("1234"))
            // Record is preserved, not wiped
            assertEquals(payload, store.getString(AppLockManager.KEY_PIN_RECORD_V2))
        }

        // Corrupted legacy SHA-256 hex
        val storeLegacy = FakeLockPreferencesStore()
        storeLegacy.putStringAtomic(AppLockManager.KEY_PIN_HASH, "zzzz_not_sha256")
        val legacyMgr = newManager(store = storeLegacy, iterations = 100_000)
        assertEquals(PinVerificationResult.CorruptedRecord, legacyMgr.verifyPinDetailed("1234"))
    }

    @Test
    fun `10, 11, 12, 13 - persistent failed attempts, progressive lockout, clock tamper protection, restart persistence, and reset on success`() {
        val store = FakeLockPreferencesStore()
        val time = FakeTimeSource(monoMs = 100_000L, wallMs = 1_765_000_000_000L, boot = 3)
        var manager = newManager(store = store, timeSource = time, iterations = 100_000)
        assertTrue(manager.setPin("2580"))
        manager.setAppLockEnabled(true)

        // Attempts 1..3: 0ms cooldown
        repeat(3) { idx ->
            val r = manager.verifyPinDetailed("0000") as PinVerificationResult.IncorrectPin
            assertEquals(idx + 1, r.failedAttempts)
            assertEquals(0L, r.remainingLockoutMs)
            assertFalse(manager.lockoutState.value.isLockedOut)
        }

        // Attempt 4: 15s lockout
        val r4 = manager.verifyPinDetailed("0000") as PinVerificationResult.IncorrectPin
        assertEquals(4, r4.failedAttempts)
        assertEquals(15_000L, r4.remainingLockoutMs)
        assertTrue(manager.lockoutState.value.isLockedOut)

        // Even correct PIN is rejected while locked out
        val duringLockout = manager.verifyPinDetailed("2580")
        assertTrue(duringLockout is PinVerificationResult.LockedOut)
        assertEquals(4, (duringLockout as PinVerificationResult.LockedOut).failedAttempts)

        // Wall-clock manipulation forward by 10 hours during same boot does NOT bypass monotonic lockout
        time.wallMs += 10L * 60L * 60L * 1000L
        val afterClockJump = manager.refreshLockoutState()
        assertTrue(afterClockJump.isLockedOut)
        assertEquals(15_000L, afterClockJump.remainingLockoutMs)

        // Simulate app process death & recreation (new AppLockManager reading same store)
        time.advanceMs(5_000L) // 5s elapsed monotonically -> 10s left
        manager = newManager(store = store, timeSource = time, iterations = 100_000)
        assertTrue(manager.isAppLocked.value)
        assertTrue(manager.lockoutState.value.isLockedOut)
        assertEquals(10_000L, manager.lockoutState.value.remainingLockoutMs)
        assertEquals(4, manager.lockoutState.value.failedAttempts)

        // Simulate normal device reboot (10s after jump -> 5s left on wall clock from original 15s)
        time.wallMs = 1_765_000_010_000L
        time.simulateReboot(newWallMs = 1_765_000_010_000L, newMonoMs = 500L)
        val afterNormalReboot = manager.refreshLockoutState()
        assertTrue(afterNormalReboot.isLockedOut)
        assertEquals(5_000L, afterNormalReboot.remainingLockoutMs)

        // Simulate device reboot with clock rewound backwards: does NOT bypass or overflow
        time.simulateReboot(newWallMs = 1_000_000_000L, newMonoMs = 200L)
        val afterTamperedReboot = manager.refreshLockoutState()
        assertTrue(afterTamperedReboot.isLockedOut)
        assertEquals(5_000L, afterTamperedReboot.remainingLockoutMs)

        // Advance past remaining 5s -> lockout expires
        time.advanceMs(5_000L)
        assertFalse(manager.refreshLockoutState().isLockedOut)

        // Attempt 5..10 progressive schedule: 30s, 60s, 120s, 300s, 900s cap
        val expectedSchedule = listOf(
            5 to 30_000L,
            6 to 60_000L,
            7 to 120_000L,
            8 to 300_000L,
            9 to 900_000L,
            10 to 900_000L
        )
        expectedSchedule.forEach { (expectedAttempt, expectedDuration) ->
            val err = manager.verifyPinDetailed("0001") as PinVerificationResult.IncorrectPin
            assertEquals(expectedAttempt, err.failedAttempts)
            assertEquals(expectedDuration, err.lockoutDurationMs)
            time.advanceMs(expectedDuration)
            assertFalse(manager.refreshLockoutState().isLockedOut)
        }

        // Successful verification resets failed-attempt state completely
        assertEquals(PinVerificationResult.Success(migratedFromLegacy = false), manager.verifyPinDetailed("2580"))
        assertEquals(0, manager.lockoutState.value.failedAttempts)
        assertFalse(manager.lockoutState.value.isLockedOut)
        assertEquals(0, store.getInt(AppLockManager.KEY_FAILED_ATTEMPTS, 0))
    }

    @Test
    fun `14 - PIN change verifies current PIN and clearLockData resets safely`() = runTest {
        val store = FakeLockPreferencesStore()
        val time = FakeTimeSource()
        val manager = newManager(store = store, timeSource = time, iterations = 100_000)

        assertTrue(manager.setPin("1122"))

        // Direct setPin cannot silently overwrite an existing PIN
        assertFalse(manager.setPin("9988"))
        assertTrue(manager.verifyPin("1122"))
        assertFalse(manager.verifyPin("9988")) // attempt #1

        // changePin rejects incorrect current PIN and increments failed attempts (#2)
        val wrongChange = manager.changePinAsync("0000", "9988")
        assertTrue(wrongChange is PinUpdateResult.VerificationFailed)
        assertEquals(2, manager.lockoutState.value.failedAttempts)
        assertTrue(manager.verifyPin("1122")) // resets counter to 0

        // changePin succeeds with correct current PIN and resets failure state
        val okChange = manager.changePinAsync("1122", "9988")
        assertEquals(PinUpdateResult.Success, okChange)
        assertFalse(manager.verifyPin("1122"))
        assertTrue(manager.verifyPin("9988"))

        // clearLockData clears PIN, flags, and lockout
        manager.setAppLockEnabled(true)
        manager.clearLockData()
        assertFalse(manager.hasPinSet.value)
        assertFalse(manager.isAppLockEnabled.value)
        assertFalse(manager.isAppLocked.value)
        assertEquals(0, manager.lockoutState.value.failedAttempts)
    }

    @Test
    fun `15 - no plaintext PIN is ever stored in preferences`() {
        val store = FakeLockPreferencesStore()
        val manager = newManager(store = store, iterations = 100_000)
        val secretPin = "649271"

        assertTrue(manager.setPin(secretPin))
        assertTrue(manager.verifyPin(secretPin))

        store.data.forEach { (key, value) ->
            assertFalse("Plaintext PIN leaked in key $key", key.contains(secretPin))
            assertFalse("Plaintext PIN leaked in value for $key", value.toString().contains(secretPin))
        }
    }

    @Test
    fun `16 - disabling App Lock or Vault Lock directly without authentication is blocked`() {
        val store = FakeLockPreferencesStore()
        val time = FakeTimeSource()
        var manager = newManager(store = store, timeSource = time, iterations = 100_000)

        assertTrue(manager.setPin("1357"))
        manager.setAppLockEnabled(true)
        manager.setVaultLockEnabled(true)
        assertTrue(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)

        // Unauthenticated disable attempts (e.g. cancelled dialog / navigation change / direct call)
        manager.setAppLockEnabled(false)
        manager.setVaultLockEnabled(false)

        assertTrue(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)
        assertTrue(store.getBoolean(AppLockManager.KEY_APP_LOCK_ENABLED, false))
        assertTrue(store.getBoolean(AppLockManager.KEY_VAULT_LOCK_ENABLED, false))

        // Process restart preserves both locks enabled
        manager = newManager(store = store, timeSource = time, iterations = 100_000)
        assertTrue(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)
        assertTrue(manager.isAppLocked.value)
        assertTrue(manager.isVaultLocked.value)
    }

    @Test
    fun `17 - incorrect PIN when disabling App Lock or Vault Lock leaves both enabled and enforces lockout`() = runTest {
        val store = FakeLockPreferencesStore()
        val time = FakeTimeSource()
        val manager = newManager(store = store, timeSource = time, iterations = 100_000)

        assertTrue(manager.setPin("2468"))
        manager.setAppLockEnabled(true)
        manager.setVaultLockEnabled(true)
        val snapshotBefore = LinkedHashMap(store.data)

        // 3 wrong attempts via disableAppLockWithPinAsync & disableVaultLockWithPinAsync
        val r1 = manager.disableAppLockWithPinAsync("0000")
        assertTrue(r1 is PinVerificationResult.IncorrectPin)
        assertEquals(1, (r1 as PinVerificationResult.IncorrectPin).failedAttempts)
        assertTrue(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)

        val r2 = manager.disableVaultLockWithPinAsync("1111")
        assertTrue(r2 is PinVerificationResult.IncorrectPin)
        assertEquals(2, (r2 as PinVerificationResult.IncorrectPin).failedAttempts)

        val r3 = manager.disableAppLockWithPinAsync("2222")
        assertTrue(r3 is PinVerificationResult.IncorrectPin)
        assertEquals(3, (r3 as PinVerificationResult.IncorrectPin).failedAttempts)

        // 4th wrong attempt triggers 15s progressive lockout and keeps both locks enabled
        val r4 = manager.disableVaultLockWithPinAsync("3333")
        assertTrue(r4 is PinVerificationResult.IncorrectPin)
        assertEquals(4, (r4 as PinVerificationResult.IncorrectPin).failedAttempts)
        assertEquals(15_000L, r4.remainingLockoutMs)
        assertTrue(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)

        // During lockout, even correct PIN or biometric auth cannot disable either lock
        val blockedApp = manager.disableAppLockWithPinAsync("2468")
        assertTrue(blockedApp is PinVerificationResult.LockedOut)
        val blockedVault = manager.disableVaultLockWithPinAsync("2468")
        assertTrue(blockedVault is PinVerificationResult.LockedOut)
        assertFalse(manager.disableAppLockAfterBiometricAuth())
        assertFalse(manager.disableVaultLockAfterBiometricAuth())
        assertTrue(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)

        // Ensure original lock flags and pin_record_v2 were never cleared or mutated
        assertEquals(true, snapshotBefore[AppLockManager.KEY_APP_LOCK_ENABLED])
        assertEquals(true, snapshotBefore[AppLockManager.KEY_VAULT_LOCK_ENABLED])
        assertEquals(
            snapshotBefore[AppLockManager.KEY_PIN_RECORD_V2],
            store.getString(AppLockManager.KEY_PIN_RECORD_V2)
        )
    }

    @Test
    fun `18 - successful PIN auth disables only selected lock, persists across restart, and resets lockout counter`() = runTest {
        val store = FakeLockPreferencesStore()
        val time = FakeTimeSource()
        var manager = newManager(store = store, timeSource = time, iterations = 100_000)

        assertTrue(manager.setPin("8080"))
        manager.setAppLockEnabled(true)
        manager.setVaultLockEnabled(true)

        // Wrong attempt first
        assertTrue(manager.disableAppLockWithPinAsync("9999") is PinVerificationResult.IncorrectPin)
        assertEquals(1, manager.lockoutState.value.failedAttempts)

        // Disabling App Lock with correct PIN disables ONLY App Lock and resets failed attempts
        val appDisable = manager.disableAppLockWithPinAsync("8080")
        assertEquals(PinVerificationResult.Success(migratedFromLegacy = false), appDisable)
        assertFalse(manager.isAppLockEnabled.value)
        assertFalse(manager.isAppLocked.value)
        assertTrue(manager.isVaultLockEnabled.value)
        assertEquals(0, manager.lockoutState.value.failedAttempts)

        // Process restart reflects App Lock OFF, Vault Lock still ON
        manager = newManager(store = store, timeSource = time, iterations = 100_000)
        assertFalse(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)

        // Disabling Vault Lock with correct PIN disables Vault Lock too
        val vaultDisable = manager.disableVaultLockWithPinAsync("8080")
        assertEquals(PinVerificationResult.Success(migratedFromLegacy = false), vaultDisable)
        assertFalse(manager.isVaultLockEnabled.value)
        assertFalse(manager.isVaultLocked.value)

        // Re-enabling both locks still works smoothly
        manager.setAppLockEnabled(true)
        manager.setVaultLockEnabled(true)
        assertTrue(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)
    }

    @Test
    fun `19 - biometric auth disables only selected lock when biometric is enabled and not locked out`() {
        val store = FakeLockPreferencesStore()
        val time = FakeTimeSource()
        val manager = newManager(store = store, timeSource = time, iterations = 100_000)

        assertTrue(manager.setPin("3690"))
        manager.setAppLockEnabled(true)
        manager.setVaultLockEnabled(true)

        // When biometrics are disabled, biometric disable methods refuse and preserve settings
        manager.setBiometricEnabled(false)
        assertFalse(manager.disableAppLockAfterBiometricAuth())
        assertFalse(manager.disableVaultLockAfterBiometricAuth())
        assertTrue(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)

        // Re-enable biometrics -> biometric verification can disable selected lock independently
        manager.setBiometricEnabled(true)
        assertTrue(manager.disableVaultLockAfterBiometricAuth())
        assertFalse(manager.isVaultLockEnabled.value)
        assertTrue(manager.isAppLockEnabled.value)

        assertTrue(manager.disableAppLockAfterBiometricAuth())
        assertFalse(manager.isAppLockEnabled.value)
    }

    @Test
    fun `20 - disabling lock with legacy SHA-256 PIN verifies and migrates cleanly`() = runTest {
        val store = FakeLockPreferencesStore()
        val legacyHash = legacySha256Hex("7531")
        store.putStringAtomic(AppLockManager.KEY_PIN_HASH, legacyHash)
        store.putBooleanAtomic(AppLockManager.KEY_APP_LOCK_ENABLED, true)
        store.putBooleanAtomic(AppLockManager.KEY_VAULT_LOCK_ENABLED, true)

        val manager = newManager(store = store, iterations = 100_000)

        // Cancelled / direct disable does nothing and leaves legacy hash intact
        manager.setAppLockEnabled(false)
        assertTrue(manager.isAppLockEnabled.value)
        assertEquals(legacyHash, store.getString(AppLockManager.KEY_PIN_HASH))

        // Correct PIN disables App Lock and migrates PIN to v2 PBKDF2
        val result = manager.disableAppLockWithPinAsync("7531")
        assertEquals(PinVerificationResult.Success(migratedFromLegacy = true), result)
        assertFalse(manager.isAppLockEnabled.value)
        assertTrue(manager.isVaultLockEnabled.value)
        assertNull(store.getString(AppLockManager.KEY_PIN_HASH))
        assertNotNull(VersionedPinRecord.parse(store.getString(AppLockManager.KEY_PIN_RECORD_V2)))
    }
}
