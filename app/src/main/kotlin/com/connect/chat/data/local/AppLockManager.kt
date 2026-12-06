package com.connect.chat.data.local

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

class AppLockManager(context: Context) {
    private val prefs = context.getSharedPreferences("connect_lock_prefs", Context.MODE_PRIVATE)

    private val _isAppLockEnabled = MutableStateFlow(prefs.getBoolean(KEY_APP_LOCK_ENABLED, false))
    val isAppLockEnabled = _isAppLockEnabled.asStateFlow()

    private val _isBiometricEnabled = MutableStateFlow(prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true))
    val isBiometricEnabled = _isBiometricEnabled.asStateFlow()

    private val _hasPinSet = MutableStateFlow(!prefs.getString(KEY_PIN_HASH, null).isNullOrBlank())
    val hasPinSet = _hasPinSet.asStateFlow()

    private val _isAppLocked = MutableStateFlow(prefs.getBoolean(KEY_APP_LOCK_ENABLED, false))
    val isAppLocked = _isAppLocked.asStateFlow()

    private val _isVaultLockEnabled = MutableStateFlow(prefs.getBoolean(KEY_VAULT_LOCK_ENABLED, false))
    val isVaultLockEnabled = _isVaultLockEnabled.asStateFlow()

    private val _isVaultLocked = MutableStateFlow(prefs.getBoolean(KEY_VAULT_LOCK_ENABLED, false))
    val isVaultLocked = _isVaultLocked.asStateFlow()

    fun setPin(pin: String) {
        val clean = pin.trim()
        if (clean.length < 4) return
        prefs.edit {
            putString(KEY_PIN_HASH, sha256(clean))
        }
        _hasPinSet.value = true
    }

    fun verifyPin(pin: String): Boolean {
        val stored = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return stored == sha256(pin.trim())
    }

    fun setAppLockEnabled(enabled: Boolean) {
        if (enabled && !_hasPinSet.value) return
        prefs.edit {
            putBoolean(KEY_APP_LOCK_ENABLED, enabled)
        }
        _isAppLockEnabled.value = enabled
        if (!enabled) {
            _isAppLocked.value = false
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit {
            putBoolean(KEY_BIOMETRIC_ENABLED, enabled)
        }
        _isBiometricEnabled.value = enabled
    }

    fun setVaultLockEnabled(enabled: Boolean) {
        if (enabled && !_hasPinSet.value) return
        prefs.edit {
            putBoolean(KEY_VAULT_LOCK_ENABLED, enabled)
        }
        _isVaultLockEnabled.value = enabled
        if (!enabled) {
            _isVaultLocked.value = false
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
        prefs.edit { clear() }
        _isAppLockEnabled.value = false
        _isBiometricEnabled.value = true
        _hasPinSet.value = false
        _isAppLocked.value = false
        _isVaultLockEnabled.value = false
        _isVaultLocked.value = false
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val KEY_APP_LOCK_ENABLED = "app_lock_enabled"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_VAULT_LOCK_ENABLED = "vault_lock_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
    }
}
