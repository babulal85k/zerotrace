package com.connect.chat.data.firebase

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.connect.chat.ConnectApp
import com.connect.chat.R
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.monetization.BackendHttpException
import com.connect.chat.data.local.models.ProfilePhotoVisibility
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthState {
    data object Loading : AuthState
    data object Unauthenticated : AuthState
    data class Authenticated(
        val uid: String,
        val displayName: String,
        val phoneNumber: String?,
        val email: String?,
        val statusMessage: String = "🔒 Storing chats strictly on this device",
        val avatarSeed: String = PublicIdentityUtils.opaqueAvatarSeed(uid),
        val avatarPhotoPath: String? = null,
        val isSuperAdmin: Boolean = false,
        val isBotAdmin: Boolean = false,
        val adminRole: String = "user",
        val discoverability: DiscoverabilitySettings = DiscoverabilitySettings(),
        val profilePhotoVisibility: ProfilePhotoVisibility = ProfilePhotoVisibility.CONTACTS
    ) : AuthState
}

sealed interface EmailAuthState {
    data object Idle : EmailAuthState
    data object Loading : EmailAuthState
    data class Info(val message: String) : EmailAuthState
    data class Error(val message: String) : EmailAuthState
}

sealed interface GoogleAuthState {
    data object Idle : GoogleAuthState
    data object Loading : GoogleAuthState
    data class Error(val message: String) : GoogleAuthState
}

class AuthManager(
    private val context: Context,
    private val repository: LocalChatRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val TAG = "AuthManager"

    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val credentialManager: CredentialManager by lazy { CredentialManager.create(context) }

    private val _authState = MutableStateFlow<AuthState>(AuthState.Loading)
    val authState = _authState.asStateFlow()

    private val _emailAuthState = MutableStateFlow<EmailAuthState>(EmailAuthState.Idle)
    val emailAuthState = _emailAuthState.asStateFlow()

    private val _googleAuthState = MutableStateFlow<GoogleAuthState>(GoogleAuthState.Idle)
    val googleAuthState = _googleAuthState.asStateFlow()

    @Volatile
    private var isEmailSignUpInProgress = false

    private val prefs by lazy {
        context.getSharedPreferences("connect_profile_prefs", Context.MODE_PRIVATE)
    }

    private var onAuthenticatedCallback: ((uid: String, name: String, phoneOrHandle: String, email: String, phoneNumber: String, statusMessage: String, avatarSeed: String, isSuperAdmin: Boolean) -> Unit)? = null

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        if (isEmailSignUpInProgress) return@AuthStateListener
        val user = firebaseAuth.currentUser
        if (user != null) {
            handleSignedInUser(user)
        } else {
            _authState.value = AuthState.Unauthenticated
        }
    }

    fun initialize(onAuthenticated: (uid: String, name: String, phoneOrHandle: String, email: String, phoneNumber: String, statusMessage: String, avatarSeed: String, isSuperAdmin: Boolean) -> Unit) {
        onAuthenticatedCallback = onAuthenticated
        try {
            auth.addAuthStateListener(authListener)
            val currentUser = auth.currentUser
            if (currentUser != null) {
                handleSignedInUser(currentUser)
            } else {
                _authState.value = AuthState.Unauthenticated
            }
        } catch (e: Throwable) {
            Log.e(TAG, "FirebaseAuth initialization error", e)
            _authState.value = AuthState.Unauthenticated
        }
    }

    private fun getDatabase(): FirebaseDatabase {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val app = FirebaseApp.getInstance()
        val configuredUrl = app.options.databaseUrl?.takeIf { it.isNotBlank() }
            ?: "https://connect-cd680-default-rtdb.asia-southeast1.firebasedatabase.app"
        return FirebaseDatabase.getInstance(app, configuredUrl)
    }

    private suspend fun isUidLockedSuperAdmin(uid: String): Boolean {
        return runCatching {
            val snap = getDatabase().getReference("system/superAdmin").get().await()
            val storedUid = snap.child("uid").getValue(String::class.java)
            val locked = snap.child("locked").getValue(Boolean::class.java) ?: false
            locked && storedUid == uid
        }.getOrElse { false }
    }

    fun clearEmailAuthMessage() {
        _emailAuthState.value = EmailAuthState.Idle
    }

    fun signInWithEmail(email: String, password: String) {
        val cleanEmail = email.trim().lowercase()
        if (!cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
            _emailAuthState.value = EmailAuthState.Error("Enter a valid email address.")
            return
        }
        if (password.isBlank()) {
            _emailAuthState.value = EmailAuthState.Error("Enter your password.")
            return
        }

        _emailAuthState.value = EmailAuthState.Loading
        scope.launch {
            try {
                auth.signInWithEmailAndPassword(cleanEmail, password).await()
                _emailAuthState.value = EmailAuthState.Idle
            } catch (e: FirebaseAuthException) {
                val msg = when (e.errorCode) {
                    "ERROR_OPERATION_NOT_ALLOWED" ->
                        "Email/Password sign-in is disabled in Firebase Console -> Authentication -> Sign-in method."
                    "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND" ->
                        "Invalid email or password."
                    else -> e.localizedMessage ?: "Email sign-in failed."
                }
                _emailAuthState.value = EmailAuthState.Error(msg)
            } catch (e: Exception) {
                _emailAuthState.value = EmailAuthState.Error(
                    e.localizedMessage ?: "Email sign-in failed."
                )
            }
        }
    }

    fun signUpWithEmail(displayName: String, email: String, password: String) {
        val cleanName = displayName.trim()
        val cleanEmail = email.trim().lowercase()
        if (cleanName.isBlank()) {
            _emailAuthState.value = EmailAuthState.Error("Enter your display name.")
            return
        }
        if (!cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
            _emailAuthState.value = EmailAuthState.Error("Enter a valid email address.")
            return
        }
        if (password.length < 6) {
            _emailAuthState.value = EmailAuthState.Error("Password must be at least 6 characters.")
            return
        }

        _emailAuthState.value = EmailAuthState.Loading
        scope.launch {
            isEmailSignUpInProgress = true
            try {
                val result = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
                val user = result.user ?: throw IllegalStateException("Account creation failed.")
                prefs.edit().putString("name_${user.uid}", cleanName).apply()
                if (ConnectApp.isInitialized) {
                    ConnectApp.instance.chatPreferences.setPostRegistrationReferralPromptPending(user.uid, true)
                }
                runCatching {
                    val profileUpdate = UserProfileChangeRequest.Builder()
                        .setDisplayName(cleanName)
                        .build()
                    user.updateProfile(profileUpdate).await()
                }
                _emailAuthState.value = EmailAuthState.Idle
                isEmailSignUpInProgress = false
                handleSignedInUser(user)
            } catch (_: FirebaseAuthUserCollisionException) {
                _emailAuthState.value = EmailAuthState.Error(
                    "An account with this email already exists. Please Sign In instead."
                )
            } catch (e: FirebaseAuthException) {
                val msg = if (e.errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
                    "Email/Password sign-in is disabled in Firebase Console -> Authentication -> Sign-in method."
                } else {
                    e.localizedMessage ?: "Account creation failed."
                }
                _emailAuthState.value = EmailAuthState.Error(msg)
            } catch (e: Exception) {
                _emailAuthState.value = EmailAuthState.Error(
                    e.localizedMessage ?: "Account creation failed."
                )
            } finally {
                isEmailSignUpInProgress = false
            }
        }
    }

    fun sendPasswordReset(email: String) {
        val cleanEmail = email.trim().lowercase()
        if (!cleanEmail.contains("@") || !cleanEmail.substringAfter("@").contains(".")) {
            _emailAuthState.value = EmailAuthState.Error("Enter your email address first to reset your password.")
            return
        }
        _emailAuthState.value = EmailAuthState.Loading
        scope.launch {
            try {
                auth.sendPasswordResetEmail(cleanEmail).await()
                _emailAuthState.value = EmailAuthState.Info("Password reset email sent to $cleanEmail.")
            } catch (e: Exception) {
                _emailAuthState.value = EmailAuthState.Error(
                    e.localizedMessage ?: "Failed to send password reset email."
                )
            }
        }
    }

    private fun handleSignedInUser(user: FirebaseUser) {
        val savedName = prefs.getString("name_${user.uid}", null)?.trim().orEmpty()
        val savedSecondaryEmail = prefs.getString("email_${user.uid}", null)?.trim()?.lowercase().orEmpty()
        val savedSecondaryPhone = prefs.getString("phone_${user.uid}", null)?.trim().orEmpty()
        val savedStatus = prefs.getString("status_${user.uid}", null)?.trim().orEmpty()
        val savedAvatarSeed = prefs.getString("avatar_seed_${user.uid}", null)?.trim().orEmpty()
        val savedAvatarPhoto = prefs.getString("avatar_photo_${user.uid}", null)?.takeIf {
            it.isNotBlank() && java.io.File(it).exists()
        }

        val resolvedEmail = user.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            ?: savedSecondaryEmail
        val resolvedPhone = user.phoneNumber?.trim()?.takeIf { it.isNotBlank() }
            ?: savedSecondaryPhone

        val handle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = resolvedEmail.ifBlank { resolvedPhone },
            email = resolvedEmail,
            phoneNumber = resolvedPhone,
            internalUid = user.uid
        )
        val name = PublicIdentityUtils.resolvePublicDisplayName(
            name = savedName.ifBlank {
                user.displayName?.takeIf { it.isNotBlank() }
                    ?: resolvedPhone.takeIf { it.isNotBlank() }
                    ?: resolvedEmail.substringBefore("@").takeIf { it.isNotBlank() }
            },
            internalUid = user.uid
        )
        val statusMessage = savedStatus.ifBlank { "🔒 Storing chats strictly on this device" }
        val avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(user.uid, savedAvatarSeed)
        val discoverability = if (ConnectApp.isInitialized) {
            ConnectApp.instance.chatPreferences.bindDiscoverabilityUser(user.uid)
        } else {
            DiscoverabilitySettings()
        }
        val photoVisibility = if (ConnectApp.isInitialized) {
            ConnectApp.instance.chatPreferences.bindProfilePhotoVisibilityUser(user.uid)
        } else {
            ProfilePhotoVisibility.CONTACTS
        }

        scope.launch {
            val claims = runCatching { user.getIdToken(false).await().claims }.getOrDefault(emptyMap())
            val claimSuper = (claims["super_admin"] as? Boolean) == true || claims["role"]?.toString() == "super_admin"
            val isSuperAdmin = claimSuper || isUidLockedSuperAdmin(user.uid)
            val isBotAdmin = isSuperAdmin || claims["role"]?.toString() == "admin" || (claims["bot_admin"] as? Boolean) == true
            val resolvedRole = when {
                isSuperAdmin -> "super_admin"
                isBotAdmin -> "admin"
                else -> "user"
            }
            val effectiveName = if (isSuperAdmin) savedName.ifBlank { user.displayName?.ifBlank { "Super Admin" } ?: "Super Admin" } else name
            if (!isSuperAdmin) {
                repository.syncSignedInUser(
                    uid = user.uid,
                    name = effectiveName,
                    phoneOrHandle = handle,
                    email = resolvedEmail,
                    phoneNumber = resolvedPhone,
                    statusMessage = statusMessage,
                    avatarSeed = avatarSeed,
                    discoverability = discoverability
                )
            }
            onAuthenticatedCallback?.invoke(
                user.uid,
                effectiveName,
                handle,
                resolvedEmail,
                resolvedPhone,
                statusMessage,
                avatarSeed,
                isSuperAdmin
            )
            _authState.value = AuthState.Authenticated(
                uid = user.uid,
                displayName = effectiveName,
                phoneNumber = resolvedPhone.takeIf { it.isNotBlank() },
                email = resolvedEmail.takeIf { it.isNotBlank() },
                statusMessage = statusMessage,
                avatarSeed = avatarSeed,
                avatarPhotoPath = savedAvatarPhoto,
                isSuperAdmin = isSuperAdmin,
                isBotAdmin = isBotAdmin,
                adminRole = resolvedRole,
                discoverability = discoverability,
                profilePhotoVisibility = photoVisibility
            )
            if (!isSuperAdmin && ConnectApp.isInitialized && !savedAvatarPhoto.isNullOrBlank()) {
                ConnectApp.instance.firebaseRelay.syncProfileAvatar(
                    photoPath = savedAvatarPhoto,
                    visibility = ConnectApp.instance.chatPreferences.getProfilePhotoVisibility(user.uid),
                    clearPhotoIfNull = false
                )
            }
        }
    }

    suspend fun refreshRoleClaims(forceRefresh: Boolean = true) {
        val user = auth.currentUser ?: return
        val claims = runCatching { user.getIdToken(forceRefresh).await().claims }.getOrDefault(emptyMap())
        val claimSuper = (claims["super_admin"] as? Boolean) == true || claims["role"]?.toString() == "super_admin"
        val isSuperAdmin = claimSuper || isUidLockedSuperAdmin(user.uid)
        val isBotAdmin = isSuperAdmin || claims["role"]?.toString() == "admin" || (claims["bot_admin"] as? Boolean) == true
        val resolvedRole = when {
            isSuperAdmin -> "super_admin"
            isBotAdmin -> "admin"
            else -> "user"
        }
        val current = _authState.value
        if (current is AuthState.Authenticated && current.uid == user.uid) {
            _authState.value = current.copy(
                isSuperAdmin = isSuperAdmin,
                isBotAdmin = isBotAdmin,
                adminRole = resolvedRole
            )
        }
    }

    fun updateProfilePhotoVisibility(visibility: ProfilePhotoVisibility) {
        val uid = auth.currentUser?.uid
            ?: (_authState.value as? AuthState.Authenticated)?.uid
            ?: return
        val localPhoto = prefs.getString("avatar_photo_$uid", null)
            ?.takeIf { it.isNotBlank() && java.io.File(it).exists() }
        if (ConnectApp.isInitialized) {
            ConnectApp.instance.chatPreferences.setProfilePhotoVisibility(uid, visibility)
            ConnectApp.instance.firebaseRelay.syncProfileAvatar(
                photoPath = localPhoto,
                visibility = visibility,
                clearPhotoIfNull = visibility == ProfilePhotoVisibility.NOBODY
            )
        }
        val current = _authState.value
        if (current is AuthState.Authenticated && current.uid == uid) {
            _authState.value = current.copy(profilePhotoVisibility = visibility)
        }
    }

    internal fun applyRemoteProfilePhotoVisibility(uid: String, visibility: ProfilePhotoVisibility) {
        if (ConnectApp.isInitialized) {
            ConnectApp.instance.chatPreferences.setProfilePhotoVisibility(uid, visibility)
        }
        val current = _authState.value
        if (current is AuthState.Authenticated && current.uid == uid) {
            _authState.value = current.copy(profilePhotoVisibility = visibility)
        }
    }

    fun updateDiscoverability(settings: DiscoverabilitySettings) {
        val uid = auth.currentUser?.uid
            ?: (_authState.value as? AuthState.Authenticated)?.uid
            ?: return
        if (ConnectApp.isInitialized) {
            ConnectApp.instance.chatPreferences.setDiscoverability(uid, settings)
            ConnectApp.instance.firebaseRelay.syncDiscoverabilitySettings(settings)
        }
        val current = _authState.value
        if (current is AuthState.Authenticated && current.uid == uid) {
            _authState.value = current.copy(discoverability = settings)
        }
        scope.launch {
            repository.updateDiscoverability(settings)
        }
    }

    internal fun applyRemoteDiscoverability(uid: String, settings: DiscoverabilitySettings) {
        if (ConnectApp.isInitialized) {
            ConnectApp.instance.chatPreferences.setDiscoverability(uid, settings)
        }
        val current = _authState.value
        if (current is AuthState.Authenticated && current.uid == uid) {
            _authState.value = current.copy(discoverability = settings)
        }
        scope.launch {
            repository.updateDiscoverability(settings)
        }
    }

    // --- Google Sign-In (Credential Manager + Firebase Auth) ---

    fun signInWithGoogle(activity: Activity) {
        val webClientIdResId = activity.resources.getIdentifier(
            "default_web_client_id",
            "string",
            activity.packageName
        )
        val webClientId = if (webClientIdResId != 0) {
            activity.getString(webClientIdResId)
        } else {
            runCatching { activity.getString(R.string.default_web_client_id) }.getOrDefault("")
        }

        if (webClientId.isBlank()) {
            _googleAuthState.value = GoogleAuthState.Error(
                "Google Sign-In is not configured in google-services.json yet. " +
                    "Enable Google provider in Firebase Console, add your SHA-1 fingerprint, and re-download app/google-services.json."
            )
            return
        }

        _googleAuthState.value = GoogleAuthState.Loading
        scope.launch {
            try {
                val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val buttonRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(signInWithGoogleOption)
                    .build()

                val result = try {
                    withContext(Dispatchers.Main) {
                        credentialManager.getCredential(
                            context = activity,
                            request = buttonRequest
                        )
                    }
                } catch (e: GetCredentialException) {
                    if (e is NoCredentialException || e is GetCredentialUnsupportedException) {
                        val googleIdOption = GetGoogleIdOption.Builder()
                            .setFilterByAuthorizedAccounts(false)
                            .setServerClientId(webClientId)
                            .setAutoSelectEnabled(false)
                            .build()
                        val fallbackRequest = GetCredentialRequest.Builder()
                            .addCredentialOption(googleIdOption)
                            .build()
                        withContext(Dispatchers.Main) {
                            credentialManager.getCredential(
                                context = activity,
                                request = fallbackRequest
                            )
                        }
                    } else {
                        throw e
                    }
                }

                val credential = result.credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                    val authResult = auth.signInWithCredential(firebaseCred).await()
                    val isNewUser = authResult.additionalUserInfo?.isNewUser == true
                    val signedInUid = authResult.user?.uid.orEmpty()
                    if (isNewUser && signedInUid.isNotBlank() && ConnectApp.isInitialized) {
                        ConnectApp.instance.chatPreferences.setPostRegistrationReferralPromptPending(signedInUid, true)
                    }
                    _googleAuthState.value = GoogleAuthState.Idle
                } else {
                    _googleAuthState.value = GoogleAuthState.Error("Unexpected credential type received.")
                }
            } catch (_: GetCredentialCancellationException) {
                _googleAuthState.value = GoogleAuthState.Idle
            } catch (e: NoCredentialException) {
                Log.w(TAG, "No Google credential found", e)
                _googleAuthState.value = GoogleAuthState.Error(
                    "No Google account available on this device or SHA-1/OAuth client not configured in Firebase Console."
                )
            } catch (e: GoogleIdTokenParsingException) {
                Log.w(TAG, "Invalid Google ID token response", e)
                _googleAuthState.value = GoogleAuthState.Error(
                    "Received an invalid Google ID token. Please try again."
                )
            } catch (e: GetCredentialException) {
                Log.w(TAG, "Credential error: ${e.type}", e)
                _googleAuthState.value = GoogleAuthState.Error(
                    e.errorMessage?.toString()
                        ?: e.localizedMessage
                        ?: "Google Sign-In failed."
                )
            } catch (e: FirebaseAuthException) {
                Log.w(TAG, "Google Firebase auth error: ${e.errorCode}", e)
                val msg = when (e.errorCode) {
                    "ERROR_OPERATION_NOT_ALLOWED" ->
                        "Google Sign-In is disabled in Firebase Console -> Authentication -> Sign-in method."
                    "ERROR_USER_DISABLED" ->
                        "This Google account has been disabled."
                    "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
                        "An account already exists with this email using a different sign-in method."
                    else -> e.localizedMessage ?: "Authentication with Firebase failed."
                }
                _googleAuthState.value = GoogleAuthState.Error(msg)
            } catch (e: Exception) {
                Log.w(TAG, "Google Firebase sign-in failed", e)
                _googleAuthState.value = GoogleAuthState.Error(
                    e.localizedMessage ?: "Authentication with Firebase failed."
                )
            }
        }
    }

    fun clearGoogleAuthError() {
        _googleAuthState.value = GoogleAuthState.Idle
    }

    fun updateDisplayName(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        val user = auth.currentUser ?: return

        prefs.edit().putString("name_${user.uid}", trimmed).apply()
        scope.launch {
            try {
                val updates = UserProfileChangeRequest.Builder()
                    .setDisplayName(trimmed)
                    .build()
                user.updateProfile(updates).await()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to update display name", e)
            }
            handleSignedInUser(user)
        }
    }

    fun updateProfile(
        displayName: String,
        statusMessage: String,
        emailInput: String?,
        phoneInput: String?,
        avatarSeed: String
    ) {
        val user = auth.currentUser ?: return
        val cleanName = displayName.trim()
        val cleanStatus = statusMessage.trim()
        val cleanSeed = avatarSeed.trim()

        val editor = prefs.edit()
        if (cleanName.isNotBlank()) {
            editor.putString("name_${user.uid}", cleanName)
        }
        if (cleanStatus.isBlank()) {
            editor.remove("status_${user.uid}")
        } else {
            editor.putString("status_${user.uid}", cleanStatus)
        }
        if (cleanSeed.isBlank()) {
            editor.remove("avatar_seed_${user.uid}")
        } else {
            editor.putString("avatar_seed_${user.uid}", cleanSeed)
        }
        if (emailInput != null) {
            val cleanEmail = emailInput.trim().lowercase()
            if (cleanEmail.isBlank()) editor.remove("email_${user.uid}") else editor.putString("email_${user.uid}", cleanEmail)
        }
        if (phoneInput != null) {
            val cleanPhone = phoneInput.trim().replace(" ", "").replace("-", "")
            if (cleanPhone.isBlank()) editor.remove("phone_${user.uid}") else editor.putString("phone_${user.uid}", cleanPhone)
        }
        editor.apply()

        scope.launch {
            if (cleanName.isNotBlank()) {
                runCatching {
                    val updates = UserProfileChangeRequest.Builder()
                        .setDisplayName(cleanName)
                        .build()
                    user.updateProfile(updates).await()
                }
            }
            handleSignedInUser(user)
        }
    }

    fun updateProfilePhoto(uri: Uri?) {
        val user = auth.currentUser ?: return
        scope.launch {
            var resolvedPath: String? = null
            if (uri == null) {
                val old = prefs.getString("avatar_photo_${user.uid}", null)
                LocalMediaManager.deleteLocalVaultFile(context, old)
                prefs.edit().remove("avatar_photo_${user.uid}").apply()
            } else {
                val savedPath = LocalMediaManager.saveProfileAvatar(context, user.uid, uri)
                if (savedPath != null) {
                    prefs.edit().putString("avatar_photo_${user.uid}", savedPath).apply()
                    resolvedPath = savedPath
                }
            }
            if (ConnectApp.isInitialized) {
                val visibility = ConnectApp.instance.chatPreferences.getProfilePhotoVisibility(user.uid)
                ConnectApp.instance.firebaseRelay.syncProfileAvatar(
                    photoPath = resolvedPath,
                    visibility = visibility,
                    clearPhotoIfNull = (uri == null)
                )
            }
            handleSignedInUser(user)
        }
    }

    fun updateSecondaryContactInfo(emailInput: String?, phoneInput: String?) {
        val user = auth.currentUser ?: return
        val editor = prefs.edit()
        if (emailInput != null) {
            val cleanEmail = emailInput.trim().lowercase()
            if (cleanEmail.isBlank()) {
                editor.remove("email_${user.uid}")
            } else {
                editor.putString("email_${user.uid}", cleanEmail)
            }
        }
        if (phoneInput != null) {
            val cleanPhone = phoneInput.trim().replace(" ", "").replace("-", "")
            if (cleanPhone.isBlank()) {
                editor.remove("phone_${user.uid}")
            } else {
                editor.putString("phone_${user.uid}", cleanPhone)
            }
        }
        editor.apply()
        handleSignedInUser(user)
    }

    fun signOut() {
        scope.launch {
            try {
                auth.signOut()
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Sign out warning", e)
            }
            _emailAuthState.value = EmailAuthState.Idle
            _googleAuthState.value = GoogleAuthState.Idle
            _authState.value = AuthState.Unauthenticated
        }
    }

    fun deleteAccount(
        onDeleteFirebaseData: suspend (String) -> Unit,
        onClearLocalLock: () -> Unit,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        val user = auth.currentUser
        if (user == null) {
            onResult(false, "No signed-in user found.")
            return
        }
        val uid = user.uid
        scope.launch(Dispatchers.IO) {
            try {
                // 1. Prefer atomic server-side deletion (RTDB + Firestore + Auth) when deployed
                var serverDeleted = false
                if (ConnectApp.isInitialized) {
                    val backendRes = ConnectApp.instance.monetizationBackendClient.deleteUserAccount()
                    if (backendRes.isSuccess) {
                        serverDeleted = true
                        runCatching { auth.signOut() }
                    } else {
                        val err = backendRes.exceptionOrNull()
                        if (err is BackendHttpException) {
                            when {
                                err.errorCode == "RECENT_LOGIN_REQUIRED" -> {
                                    withContext(Dispatchers.Main) {
                                        onResult(
                                            false,
                                            "For security, please Sign Out and Sign In again before deleting your account."
                                        )
                                    }
                                    return@launch
                                }
                                err.statusCode == 404 -> {
                                    // Cloud Function not yet deployed; fall through to guarded client deletion
                                }
                                else -> throw err
                            }
                        } else if (err != null) {
                            throw err
                        }
                    }
                }

                if (!serverDeleted) {
                    // Check recent login BEFORE mutating RTDB directory so user is never left orphaned
                    val tokenResult = user.getIdToken(false).await()
                    val authTimeSec = tokenResult.authTimestamp
                    val nowSec = System.currentTimeMillis() / 1000L
                    if (authTimeSec > 0L && (nowSec - authTimeSec) > 300L) {
                        withContext(Dispatchers.Main) {
                            onResult(
                                false,
                                "For security, please Sign Out and Sign In again before deleting your account."
                            )
                        }
                        return@launch
                    }

                    // Delete user directory, presence, invites, stats, and transit entries from Firebase
                    onDeleteFirebaseData(uid)

                    // Delete Firebase Auth account
                    user.delete().await()
                }

                // 2. Clear local device profile, SQLite database (including contacts & vault), media, and lock preferences
                val savedAvatarPath = prefs.getString("avatar_photo_$uid", null)
                LocalMediaManager.deleteLocalVaultFile(context, savedAvatarPath)
                prefs.edit()
                    .remove("name_$uid")
                    .remove("status_$uid")
                    .remove("avatar_seed_$uid")
                    .remove("avatar_photo_$uid")
                    .remove("email_$uid")
                    .remove("phone_$uid")
                    .remove("last_force_disconnect_$uid")
                    .apply()
                repository.clearAccountData()
                onClearLocalLock()
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (_: Exception) {}

                _emailAuthState.value = EmailAuthState.Idle
                _googleAuthState.value = GoogleAuthState.Idle
                _authState.value = AuthState.Unauthenticated
                withContext(Dispatchers.Main) {
                    onResult(true, null)
                }
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                Log.w(TAG, "Recent login required for user deletion", e)
                withContext(Dispatchers.Main) {
                    onResult(
                        false,
                        "For security, please Sign Out and Sign In again before deleting your account."
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete user account", e)
                withContext(Dispatchers.Main) {
                    onResult(false, e.localizedMessage ?: "Failed to delete account.")
                }
            }
        }
    }
}
