package com.connect.chat.data.invite

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.connect.chat.ConnectApp
import com.connect.chat.data.firebase.FirebaseTransitConfig
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.InvitationPreview
import com.connect.chat.data.local.models.InvitationRecord
import com.connect.chat.data.local.models.InviteAcceptResult
import com.connect.chat.data.local.models.InviteCreationOutcome
import com.connect.chat.data.local.models.InviteErrorCode
import com.connect.chat.data.local.models.InviteExpiryOption
import com.connect.chat.data.local.models.InviteMethod
import com.connect.chat.data.local.models.InvitePreviewResult
import com.connect.chat.data.local.models.InviteRedemptionEvent
import com.connect.chat.data.local.models.InviteStatus
import com.connect.chat.data.local.models.ProfilePhotoVisibility
import com.connect.chat.data.local.models.SystemFeature
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

enum class InviteShareChannel(val label: String, val packageName: String?) {
    SYSTEM_CHOOSER("More Apps", null),
    WHATSAPP("WhatsApp", "com.whatsapp"),
    TELEGRAM("Telegram", "org.telegram.messenger"),
    SMS("SMS", null),
    EMAIL("Email", null)
}

class InviteManager(
    private val context: Context,
    private val repository: LocalChatRepository,
    private val chatPreferences: ChatPreferences,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val tag = "InviteManager"
    private val functionsBaseUrl: String = FirebaseTransitConfig().functionsBaseUrl

    private var database: FirebaseDatabase? = null
    private var activeObservedUid: String = ""
    private var claimsRef: DatabaseReference? = null
    private var claimsListener: ChildEventListener? = null
    private var userInvitesRef: DatabaseReference? = null
    private var userInvitesListener: ValueEventListener? = null

    private val _pendingDeepLinkInvite = MutableStateFlow<ParsedInviteInput?>(null)
    val pendingDeepLinkInvite = _pendingDeepLinkInvite.asStateFlow()

    private val _showPostRegistrationReferralPrompt = MutableStateFlow(false)
    val showPostRegistrationReferralPrompt = _showPostRegistrationReferralPrompt.asStateFlow()

    init {
        chatPreferences.getPendingInvite()?.let { (token, code) ->
            val parsed = ParsedInviteInput(token = token, referralCode = code)
            if (parsed.isValid) {
                _pendingDeepLinkInvite.value = parsed
            }
        }
    }

    private class BackendUnavailableException(message: String) : IllegalStateException(message)

    private class BackendRejectedException(
        val code: InviteErrorCode,
        message: String,
        val existingInviteId: String? = null
    ) : IllegalStateException(message)

    @Synchronized
    private fun getDatabase(): FirebaseDatabase? {
        database?.let { return it }
        return runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            val app = FirebaseApp.getInstance()
            val url = app.options.databaseUrl?.takeIf { it.isNotBlank() }
                ?: FirebaseTransitConfig().databaseUrl
            FirebaseDatabase.getInstance(app, url).also { database = it }
        }.onFailure {
            Log.w(tag, "Firebase database unavailable: ${it.message}")
        }.getOrNull()
    }

    fun onUserAuthenticated(uid: String, isSuperAdmin: Boolean) {
        if (uid.isBlank() || isSuperAdmin) return
        if (activeObservedUid == uid && claimsListener != null) return
        detachObservers()
        activeObservedUid = uid

        if (chatPreferences.isPostRegistrationReferralPromptPending(uid) &&
            _pendingDeepLinkInvite.value == null
        ) {
            _showPostRegistrationReferralPrompt.value = true
        }

        val db = getDatabase() ?: return
        val cRef = db.getReference("inviteClaims").child(uid)
        val uRef = db.getReference("userInvites").child(uid)
        claimsRef = cRef
        userInvitesRef = uRef

        val cListener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                handleClaimSnapshot(uid, snapshot)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                handleClaimSnapshot(uid, snapshot)
            }

            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {}
        }
        cRef.addChildEventListener(cListener)
        claimsListener = cListener

        val uListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                scope.launch {
                    snapshot.children.forEach { child ->
                        val inviteId = child.key ?: return@forEach
                        val usedCount = (child.child("usedCount").value as? Number)?.toInt() ?: 0
                        val lastUsedAt = (child.child("lastUsedAt").value as? Number)?.toLong() ?: 0L
                        val revokedAt = (child.child("revokedAt").value as? Number)?.toLong() ?: 0L
                        val statusStr = (child.child("status").value as? String).orEmpty()
                        val local = repository.getInvitationById(inviteId)
                        if (local != null) {
                            val parsedStatus = runCatching { InviteStatus.valueOf(statusStr) }
                                .getOrDefault(local.status)
                            val updated = local.copy(
                                usedCount = maxOf(local.usedCount, usedCount),
                                lastUsedAt = if (lastUsedAt > 0L) lastUsedAt else local.lastUsedAt,
                                revokedAt = if (revokedAt > 0L) revokedAt else local.revokedAt,
                                status = InviteTokenUtils.resolveStatus(
                                    status = parsedStatus,
                                    revokedAt = if (revokedAt > 0L) revokedAt else local.revokedAt,
                                    expiresAt = local.expiresAt,
                                    usedCount = maxOf(local.usedCount, usedCount),
                                    maxUses = local.maxUses
                                )
                            )
                            repository.upsertInvitation(updated)
                        }
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        }
        uRef.addValueEventListener(uListener)
        userInvitesListener = uListener
    }

    fun onUserSignedOut() {
        detachObservers()
        activeObservedUid = ""
        _showPostRegistrationReferralPrompt.value = false
    }

    private fun detachObservers() {
        claimsListener?.let { claimsRef?.removeEventListener(it) }
        userInvitesListener?.let { userInvitesRef?.removeEventListener(it) }
        claimsListener = null
        userInvitesListener = null
        claimsRef = null
        userInvitesRef = null
    }

    private fun handleClaimSnapshot(inviterUid: String, inviteNode: DataSnapshot) {
        val inviteId = inviteNode.key ?: return
        scope.launch {
            val db = getDatabase()
            var highestAcceptedAt = 0L
            var claimCount = 0
            for (accepterSnap in inviteNode.children) {
                val accepterUid = accepterSnap.key ?: continue
                if (accepterUid == inviterUid) continue
                claimCount++
                val accepterName = accepterSnap.child("accepterName").getValue(String::class.java)
                    ?.trim()?.ifBlank { "ZeroTrace Friend" } ?: "ZeroTrace Friend"
                val acceptedAt = accepterSnap.child("acceptedAt").getValue(Long::class.java)
                    ?: System.currentTimeMillis()
                if (acceptedAt > highestAcceptedAt) highestAcceptedAt = acceptedAt

                repository.upsertInviteRedemption(
                    InviteRedemptionEvent(
                        id = "${inviteId}_$accepterUid",
                        inviteId = inviteId,
                        accepterUid = accepterUid,
                        accepterName = accepterName,
                        acceptedAt = acceptedAt
                    )
                )

                // Sync approved contact relationship without auto-creating a conversation
                val existing = repository.getContact(accepterUid)
                if (existing == null || !existing.isSaved) {
                    repository.saveInvitedContactWithoutConversation(
                        Contact(
                            id = accepterUid,
                            name = accepterName,
                            phoneOrHandle = "Connected via Invite",
                            statusMessage = "Connected via ZeroTrace Invite",
                            avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(accepterUid),
                            isOnline = false,
                            isSaved = true,
                            isBlocked = false
                        )
                    )
                }
                if (db != null) {
                    runCatching {
                        db.getReference("contacts").child(inviterUid).child(accepterUid).setValue(true).await()
                    }
                }
            }

            val local = repository.getInvitationById(inviteId)
            if (local != null && claimCount > local.usedCount) {
                val effective = InviteTokenUtils.resolveStatus(
                    status = local.status,
                    revokedAt = local.revokedAt,
                    expiresAt = local.expiresAt,
                    usedCount = claimCount,
                    maxUses = local.maxUses
                )
                repository.updateInvitationUsage(
                    inviteId = inviteId,
                    usedCount = claimCount,
                    lastUsedAt = highestAcceptedAt,
                    status = effective
                )
                if (db != null) {
                    runCatching {
                        db.getReference("userInvites").child(inviterUid).child(inviteId).updateChildren(
                            mapOf(
                                "usedCount" to claimCount,
                                "lastUsedAt" to highestAcceptedAt,
                                "status" to effective.name
                            )
                        ).await()
                    }
                }
            }
        }
    }

    fun dismissPostRegistrationReferralPrompt(uid: String) {
        if (uid.isNotBlank()) {
            chatPreferences.setPostRegistrationReferralPromptPending(uid, false)
        }
        _showPostRegistrationReferralPrompt.value = false
    }

    fun handleIncomingIntent(intent: Intent?): ParsedInviteInput? {
        if (intent == null) return null
        val dataString = intent.dataString ?: intent.getStringExtra(Intent.EXTRA_TEXT)
        val parsed = InviteTokenUtils.parseInviteInput(dataString) ?: return null
        chatPreferences.savePendingInvite(parsed.token, parsed.referralCode)
        _pendingDeepLinkInvite.value = parsed
        return parsed
    }

    fun consumePendingDeepLinkInvite() {
        chatPreferences.clearPendingInvite()
        _pendingDeepLinkInvite.value = null
    }

    fun checkPlayInstallReferrerIfNeeded() {
        if (chatPreferences.isInstallReferrerChecked()) return
        scope.launch {
            runCatching {
                val client = InstallReferrerClient.newBuilder(context).build()
                client.startConnection(object : InstallReferrerStateListener {
                    override fun onInstallReferrerSetupFinished(responseCode: Int) {
                        scope.launch {
                            try {
                                if (responseCode == InstallReferrerClient.InstallReferrerResponse.OK) {
                                    val details = client.installReferrer
                                    val parsed = InviteTokenUtils.parsePlayInstallReferrer(details?.installReferrer)
                                    if (parsed != null && _pendingDeepLinkInvite.value == null) {
                                        chatPreferences.savePendingInvite(parsed.token, parsed.referralCode)
                                        _pendingDeepLinkInvite.value = parsed
                                    }
                                }
                                chatPreferences.setInstallReferrerChecked(true)
                            } catch (e: Throwable) {
                                Log.w(tag, "Install referrer read error: ${e.message}")
                            } finally {
                                runCatching { client.endConnection() }
                            }
                        }
                    }

                    override fun onInstallReferrerServiceDisconnected() {}
                })
            }.onFailure {
                chatPreferences.setInstallReferrerChecked(true)
            }
        }
    }

    suspend fun getOrCreatePrimaryInvite(
        inviterUid: String,
        inviterName: String,
        inviterAvatarSeed: String
    ): InvitationRecord {
        val existing = repository.getInvitationsForUser(inviterUid)
            .firstOrNull {
                it.effectiveStatus() == InviteStatus.ACTIVE &&
                    it.recipientKeyHash.isBlank() &&
                    it.method in setOf(InviteMethod.LINK, InviteMethod.QR, InviteMethod.REFERRAL_CODE)
            }
        if (existing != null) return existing
        return createInvitation(
            inviterUid = inviterUid,
            inviterName = inviterName,
            inviterAvatarSeed = inviterAvatarSeed,
            method = InviteMethod.LINK,
            maxUses = 10,
            expiryOption = InviteExpiryOption.DAYS_7
        ).getOrThrow().record
    }

    private fun isInvitesFeatureDisabled(): Boolean =
        ConnectApp.isInitialized && !ConnectApp.instance.firebaseRelay.isFeatureEnabled(SystemFeature.INVITES)

    suspend fun createInvitation(
        inviterUid: String,
        inviterName: String,
        inviterAvatarSeed: String,
        method: InviteMethod = InviteMethod.LINK,
        maxUses: Int = 5,
        expiryOption: InviteExpiryOption = InviteExpiryOption.DAYS_7,
        recipientHint: String = "",
        recipientIdentifierForDedupe: String = "",
        replaceDuplicate: Boolean = false
    ): Result<InviteCreationOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            if (isInvitesFeatureDisabled()) {
                throw BackendRejectedException(
                    InviteErrorCode.FEATURE_DISABLED,
                    "Invites and referral codes are currently disabled by the administrator."
                )
            }
            val uid = inviterUid.ifBlank {
                FirebaseAuth.getInstance().currentUser?.uid
                    ?: throw IllegalStateException("Please sign in to create an invitation.")
            }

            val recipientKeyHash = if (recipientIdentifierForDedupe.isNotBlank()) {
                InviteTokenUtils.hashContactRecipient(recipientIdentifierForDedupe)
            } else {
                ""
            }

            if (recipientKeyHash.isNotBlank() && !replaceDuplicate) {
                val existingLocal = repository.getActiveInvitationForRecipientHash(uid, recipientKeyHash)
                if (existingLocal != null) {
                    return@runCatching InviteCreationOutcome(existingLocal, reusedDuplicate = true)
                }
            }

            val inviteId = UUID.randomUUID().toString()
            val token = InviteTokenUtils.generateSecureToken()
            val tokenHash = InviteTokenUtils.hashToken(token)
            val referralCode = InviteTokenUtils.generateReferralCode()
            val referralCodeHash = InviteTokenUtils.hashReferralCode(referralCode)
            val inviteUrl = InviteTokenUtils.buildInviteUrl(token)
            val now = System.currentTimeMillis()
            val clampedMaxUses = maxUses.coerceIn(1, 100)
            val expiresAt = now + expiryOption.durationMs

            val cleanName = inviterName.trim().ifBlank { "ZeroTrace User" }.take(80)
            val usernameSlug = cleanName.lowercase().replace(Regex("[^a-z0-9._-]"), "").take(24)
            val cleanSeed = PublicIdentityUtils.opaqueAvatarSeed(uid, inviterAvatarSeed).take(128)

            val payload = JSONObject()
                .put("inviteId", inviteId)
                .put("tokenHash", tokenHash)
                .put("referralCodeHash", referralCodeHash)
                .put("maxUses", clampedMaxUses)
                .put("expiresInMs", expiryOption.durationMs)
                .put("inviterName", cleanName)
                .put("inviterUsername", usernameSlug)
                .put("inviterAvatarSeed", cleanSeed)
                .put("method", method.name)
                .put("recipientKeyHash", recipientKeyHash)
                .put("replaceDuplicate", replaceDuplicate)

            var serverExpiresAt = expiresAt
            try {
                val resp = postJson("createInvitation", payload)
                serverExpiresAt = resp.optLong("expiresAt", expiresAt)
            } catch (_: BackendUnavailableException) {
                createInvitationInRtdb(
                    uid = uid,
                    inviteId = inviteId,
                    tokenHash = tokenHash,
                    referralCodeHash = referralCodeHash,
                    maxUses = clampedMaxUses,
                    createdAt = now,
                    expiresAt = expiresAt,
                    inviterName = cleanName,
                    inviterUsername = usernameSlug,
                    inviterAvatarSeed = cleanSeed,
                    method = method,
                    recipientKeyHash = recipientKeyHash,
                    replaceDuplicate = replaceDuplicate
                )
            } catch (dup: BackendRejectedException) {
                if (dup.code == InviteErrorCode.DUPLICATE_INVITE && !dup.existingInviteId.isNullOrBlank()) {
                    val existingLocal = repository.getInvitationById(dup.existingInviteId)
                    if (existingLocal != null) {
                        return@runCatching InviteCreationOutcome(existingLocal, reusedDuplicate = true)
                    }
                }
                throw dup
            }

            val record = InvitationRecord(
                id = inviteId,
                token = token,
                tokenHash = tokenHash,
                referralCode = referralCode,
                referralCodeHash = referralCodeHash,
                inviteUrl = inviteUrl,
                inviterUid = uid,
                inviterName = cleanName,
                inviterAvatarSeed = cleanSeed,
                method = method,
                recipientHint = recipientHint.take(80),
                recipientKeyHash = recipientKeyHash,
                maxUses = clampedMaxUses,
                usedCount = 0,
                createdAt = now,
                expiresAt = serverExpiresAt,
                status = InviteStatus.ACTIVE
            )
            repository.upsertInvitation(record)
            InviteCreationOutcome(record, reusedDuplicate = false)
        }
    }

    suspend fun previewInvitation(rawInput: String): InvitePreviewResult = withContext(Dispatchers.IO) {
        if (isInvitesFeatureDisabled()) {
            return@withContext InvitePreviewResult.Error(
                InviteErrorCode.FEATURE_DISABLED,
                "Invites and referral codes are currently disabled by the administrator."
            )
        }
        val currentUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        if (currentUid.isBlank()) {
            return@withContext InvitePreviewResult.Error(
                InviteErrorCode.UNAUTHENTICATED,
                "Please sign in to inspect this invitation."
            )
        }

        val parsed = InviteTokenUtils.parseInviteInput(rawInput)
            ?: return@withContext InvitePreviewResult.Error(
                InviteErrorCode.INVALID_TOKEN,
                "Invalid invitation link or referral code format."
            )

        try {
            val payload = JSONObject()
                .put("token", parsed.token)
                .put("referralCode", parsed.referralCode)
            val json = postJson("previewInvitation", payload)
            val statusStr = json.optString("status", InviteStatus.ACTIVE.name)
            val status = runCatching { InviteStatus.valueOf(statusStr) }.getOrDefault(InviteStatus.ACTIVE)
            val avatarB64 = json.optString("inviterAvatarPhotoBase64").takeIf { it.isNotBlank() }
            InvitePreviewResult.Ready(
                InvitationPreview(
                    inviteId = json.optString("inviteId"),
                    token = parsed.token,
                    referralCode = parsed.referralCode,
                    inviterUid = json.optString("inviterUid"),
                    inviterName = json.optString("inviterName", "ZeroTrace User"),
                    inviterUsername = json.optString("inviterUsername"),
                    inviterAvatarSeed = PublicIdentityUtils.opaqueAvatarSeed(
                        json.optString("inviterUid"),
                        json.optString("inviterAvatarSeed")
                    ),
                    inviterAvatarPhotoBase64 = avatarB64,
                    status = status,
                    expiresAt = json.optLong("expiresAt"),
                    remainingUses = json.optInt("remainingUses"),
                    maxUses = json.optInt("maxUses", 1),
                    alreadyConnected = json.optBoolean("alreadyConnected", false),
                    alreadyAcceptedByMe = json.optBoolean("alreadyAcceptedByMe", false),
                    isSelfInvite = json.optBoolean("isSelfInvite", false)
                )
            )
        } catch (_: BackendUnavailableException) {
            previewInvitationViaRtdb(currentUid, parsed)
        } catch (err: BackendRejectedException) {
            InvitePreviewResult.Error(err.code, err.message ?: "Invitation is unavailable.")
        } catch (err: Throwable) {
            InvitePreviewResult.Error(
                InviteErrorCode.NETWORK_ERROR,
                err.localizedMessage ?: "Unable to verify invitation right now."
            )
        }
    }

    suspend fun acceptInvitation(
        token: String = "",
        referralCode: String = "",
        accepterName: String
    ): InviteAcceptResult = withContext(Dispatchers.IO) {
        if (isInvitesFeatureDisabled()) {
            return@withContext InviteAcceptResult.Error(
                InviteErrorCode.FEATURE_DISABLED,
                "Invites and referral codes are currently disabled by the administrator."
            )
        }
        val currentUid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        if (currentUid.isBlank()) {
            return@withContext InviteAcceptResult.Error(
                InviteErrorCode.UNAUTHENTICATED,
                "Please sign in first to accept this invitation."
            )
        }

        val cleanToken = InviteTokenUtils.normalizeToken(token).orEmpty()
        val cleanCode = InviteTokenUtils.normalizeReferralCode(referralCode).orEmpty()
        if (cleanToken.isBlank() && cleanCode.isBlank()) {
            return@withContext InviteAcceptResult.Error(
                InviteErrorCode.INVALID_TOKEN,
                "Invalid invitation token or referral code."
            )
        }

        try {
            val payload = JSONObject()
                .put("token", cleanToken)
                .put("referralCode", cleanCode)
                .put("accepterName", accepterName.trim().ifBlank { "ZeroTrace User" }.take(80))
            val json = postJson("acceptInvitation", payload)
            val inviteId = json.optString("inviteId")
            val inviterObj = json.optJSONObject("inviter") ?: JSONObject()
            val inviterUid = inviterObj.optString("uid")
            val inviterName = inviterObj.optString("displayName", "ZeroTrace User")
            val inviterUsername = inviterObj.optString("username")
            val inviterSeed = PublicIdentityUtils.opaqueAvatarSeed(
                inviterUid,
                inviterObj.optString("avatarSeed")
            )
            val avatarB64 = inviterObj.optString("avatarPhotoBase64").trim()

            var photoPath: String? = null
            if (avatarB64.isNotBlank() && inviterUid.isNotBlank()) {
                photoPath = LocalMediaManager.savePeerAvatarFromBase64(context, inviterUid, avatarB64)
            }

            val contact = Contact(
                id = inviterUid,
                name = inviterName,
                phoneOrHandle = if (inviterUsername.isNotBlank()) "@$inviterUsername" else "Connected via Invite",
                statusMessage = "Connected via ZeroTrace Invite",
                avatarSeed = inviterSeed,
                isOnline = false,
                isSaved = true,
                isBlocked = false
            )
            // Save contact with consent WITHOUT auto-creating a conversation
            repository.saveInvitedContactWithoutConversation(contact)
            consumePendingDeepLinkInvite()
            InviteAcceptResult.Connected(inviteId = inviteId, contact = contact, inviterPhotoPath = photoPath)
        } catch (_: BackendUnavailableException) {
            acceptInvitationViaRtdb(currentUid, accepterName, cleanToken, cleanCode)
        } catch (err: BackendRejectedException) {
            InviteAcceptResult.Error(err.code, err.message ?: "Could not accept invitation.")
        } catch (err: Throwable) {
            InviteAcceptResult.Error(
                InviteErrorCode.NETWORK_ERROR,
                err.localizedMessage ?: "Failed to accept invitation."
            )
        }
    }

    suspend fun revokeInvitation(inviteId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val uid = FirebaseAuth.getInstance().currentUser?.uid
                ?: throw IllegalStateException("Authentication required.")
            val local = repository.getInvitationById(inviteId)
            val now = System.currentTimeMillis()
            try {
                postJson("revokeInvitation", JSONObject().put("inviteId", inviteId))
            } catch (_: BackendUnavailableException) {
                val db = getDatabase()
                if (db != null) {
                    val updates = mutableMapOf<String, Any?>(
                        "userInvites/$uid/$inviteId/status" to InviteStatus.REVOKED.name,
                        "userInvites/$uid/$inviteId/revokedAt" to now
                    )
                    if (local != null) {
                        updates["inviteTokens/${local.tokenHash}/status"] = InviteStatus.REVOKED.name
                        updates["inviteTokens/${local.tokenHash}/revokedAt"] = now
                        if (local.referralCodeHash.isNotBlank()) {
                            updates["referralCodes/${local.referralCodeHash}/status"] = InviteStatus.REVOKED.name
                            updates["referralCodes/${local.referralCodeHash}/revokedAt"] = now
                        }
                        if (local.recipientKeyHash.isNotBlank()) {
                            updates["userActiveRecipientInvites/$uid/${local.recipientKeyHash}"] = null
                        }
                    }
                    db.reference.updateChildren(updates).await()
                }
            }
            repository.markInvitationRevoked(inviteId, now)
        }
    }

    private suspend fun createInvitationInRtdb(
        uid: String,
        inviteId: String,
        tokenHash: String,
        referralCodeHash: String,
        maxUses: Int,
        createdAt: Long,
        expiresAt: Long,
        inviterName: String,
        inviterUsername: String,
        inviterAvatarSeed: String,
        method: InviteMethod,
        recipientKeyHash: String,
        replaceDuplicate: Boolean
    ) {
        val db = getDatabase() ?: throw IllegalStateException("Firebase database unavailable.")
        if (recipientKeyHash.isNotBlank()) {
            val existingRef = db.getReference("userActiveRecipientInvites").child(uid).child(recipientKeyHash)
            val snap = existingRef.get().await()
            if (snap.exists()) {
                val existingInviteId = snap.child("inviteId").getValue(String::class.java).orEmpty()
                val existingTokenHash = snap.child("tokenHash").getValue(String::class.java).orEmpty()
                if (existingInviteId.isNotBlank() && existingTokenHash.isNotBlank()) {
                    val tokSnap = db.getReference("inviteTokens").child(existingTokenHash).get().await()
                    if (tokSnap.exists()) {
                        val st = runCatching {
                            InviteStatus.valueOf(tokSnap.child("status").getValue(String::class.java).orEmpty())
                        }.getOrDefault(InviteStatus.ACTIVE)
                        val exp = tokSnap.child("expiresAt").getValue(Long::class.java) ?: 0L
                        val used = tokSnap.child("usedCount").getValue(Long::class.java)?.toInt() ?: 0
                        val max = tokSnap.child("maxUses").getValue(Long::class.java)?.toInt() ?: 1
                        val rev = tokSnap.child("revokedAt").getValue(Long::class.java)
                        val eff = InviteTokenUtils.resolveStatus(st, rev, exp, used, max)
                        if (eff == InviteStatus.ACTIVE) {
                            if (!replaceDuplicate) {
                                throw BackendRejectedException(
                                    InviteErrorCode.DUPLICATE_INVITE,
                                    "An active invitation already exists for this contact.",
                                    existingInviteId = existingInviteId
                                )
                            }
                            revokeInvitation(existingInviteId)
                        }
                    }
                }
            }
        }

        val tokenPayload = mapOf(
            "inviteId" to inviteId,
            "tokenHash" to tokenHash,
            "referralCodeHash" to referralCodeHash,
            "inviterUid" to uid,
            "inviterName" to inviterName,
            "inviterUsername" to inviterUsername,
            "inviterAvatarSeed" to inviterAvatarSeed,
            "maxUses" to maxUses,
            "usedCount" to 0,
            "createdAt" to createdAt,
            "expiresAt" to expiresAt,
            "revokedAt" to 0L,
            "lastUsedAt" to 0L,
            "status" to InviteStatus.ACTIVE.name
        )
        val referralPayload = mapOf(
            "inviteId" to inviteId,
            "tokenHash" to tokenHash,
            "codeHash" to referralCodeHash,
            "inviterUid" to uid,
            "inviterName" to inviterName,
            "inviterUsername" to inviterUsername,
            "inviterAvatarSeed" to inviterAvatarSeed,
            "maxUses" to maxUses,
            "usedCount" to 0,
            "createdAt" to createdAt,
            "expiresAt" to expiresAt,
            "revokedAt" to 0L,
            "status" to InviteStatus.ACTIVE.name
        )
        val userInvitePayload = mapOf(
            "inviteId" to inviteId,
            "tokenHash" to tokenHash,
            "referralCodeHash" to referralCodeHash,
            "method" to method.name,
            "recipientKeyHash" to recipientKeyHash,
            "maxUses" to maxUses,
            "usedCount" to 0,
            "createdAt" to createdAt,
            "expiresAt" to expiresAt,
            "revokedAt" to 0L,
            "lastUsedAt" to 0L,
            "status" to InviteStatus.ACTIVE.name
        )

        val updates = mutableMapOf<String, Any?>(
            "inviteTokens/$tokenHash" to tokenPayload,
            "referralCodes/$referralCodeHash" to referralPayload,
            "userInvites/$uid/$inviteId" to userInvitePayload
        )
        if (recipientKeyHash.isNotBlank()) {
            updates["userActiveRecipientInvites/$uid/$recipientKeyHash"] = mapOf(
                "inviteId" to inviteId,
                "tokenHash" to tokenHash,
                "createdAt" to createdAt,
                "expiresAt" to expiresAt
            )
        }
        db.reference.updateChildren(updates).await()
    }

    private suspend fun resolveTokenHashInRtdb(db: FirebaseDatabase, parsed: ParsedInviteInput): String? {
        if (parsed.token.isNotBlank()) {
            return InviteTokenUtils.hashToken(parsed.token)
        }
        if (parsed.referralCode.isNotBlank()) {
            val codeHash = InviteTokenUtils.hashReferralCode(parsed.referralCode)
            val snap = runCatching { db.getReference("referralCodes").child(codeHash).get().await() }.getOrNull()
            if (snap != null && snap.exists()) {
                return snap.child("tokenHash").getValue(String::class.java)?.takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private suspend fun previewInvitationViaRtdb(
        currentUid: String,
        parsed: ParsedInviteInput
    ): InvitePreviewResult {
        val db = getDatabase() ?: return InvitePreviewResult.Error(
            InviteErrorCode.NETWORK_ERROR,
            "Firebase database unavailable."
        )
        val tokenHash = resolveTokenHashInRtdb(db, parsed) ?: return InvitePreviewResult.Error(
            InviteErrorCode.INVALID_TOKEN,
            "Invitation not found or invalid."
        )
        val snap = runCatching { db.getReference("inviteTokens").child(tokenHash).get().await() }.getOrNull()
        if (snap == null || !snap.exists()) {
            return InvitePreviewResult.Error(InviteErrorCode.INVALID_TOKEN, "Invitation not found or invalid.")
        }

        val inviteId = snap.child("inviteId").getValue(String::class.java).orEmpty()
        val inviterUid = snap.child("inviterUid").getValue(String::class.java).orEmpty()
        if (inviteId.isBlank() || inviterUid.isBlank()) {
            return InvitePreviewResult.Error(InviteErrorCode.INVALID_TOKEN, "Invitation not found or invalid.")
        }

        val blockedByInviter = runCatching {
            db.getReference("blocks").child(inviterUid).child(currentUid).get().await().exists()
        }.getOrDefault(false)
        val blockedByMe = inviterUid in repository.getBlockedContactIds() || runCatching {
            db.getReference("blocks").child(currentUid).child(inviterUid).get().await().exists()
        }.getOrDefault(false)
        if (blockedByInviter || blockedByMe) {
            return InvitePreviewResult.Error(InviteErrorCode.BLOCKED, "This invitation is unavailable.")
        }

        val statusRaw = snap.child("status").getValue(String::class.java).orEmpty()
        val revokedAt = snap.child("revokedAt").getValue(Long::class.java)
        val expiresAt = snap.child("expiresAt").getValue(Long::class.java) ?: 0L
        val usedCount = snap.child("usedCount").getValue(Long::class.java)?.toInt() ?: 0
        val maxUses = snap.child("maxUses").getValue(Long::class.java)?.toInt() ?: 1
        val effectiveStatus = InviteTokenUtils.resolveStatus(
            status = runCatching { InviteStatus.valueOf(statusRaw) }.getOrDefault(InviteStatus.ACTIVE),
            revokedAt = revokedAt,
            expiresAt = expiresAt,
            usedCount = usedCount,
            maxUses = maxUses
        )
        val alreadyAcceptedByMe = runCatching {
            db.getReference("inviteUserRedemptions").child(currentUid).child(inviteId).get().await().exists()
        }.getOrDefault(false)
        val alreadyConnected = repository.getContact(inviterUid)?.isSaved == true

        val avatarSnap = runCatching { db.getReference("avatars").child(inviterUid).get().await() }.getOrNull()
        val avatarVis = avatarSnap?.child("visibility")?.getValue(String::class.java).orEmpty()
        val avatarB64 = if (avatarSnap != null && avatarSnap.exists() &&
            (avatarVis == ProfilePhotoVisibility.EVERYONE.name ||
                (avatarVis == ProfilePhotoVisibility.CONTACTS.name && alreadyConnected))
        ) {
            avatarSnap.child("photoBase64").getValue(String::class.java)?.takeIf { it.isNotBlank() }
        } else {
            null
        }

        return InvitePreviewResult.Ready(
            InvitationPreview(
                inviteId = inviteId,
                token = parsed.token,
                referralCode = parsed.referralCode,
                inviterUid = inviterUid,
                inviterName = snap.child("inviterName").getValue(String::class.java).orEmpty().ifBlank { "ZeroTrace User" },
                inviterUsername = snap.child("inviterUsername").getValue(String::class.java).orEmpty(),
                inviterAvatarSeed = PublicIdentityUtils.opaqueAvatarSeed(
                    inviterUid,
                    snap.child("inviterAvatarSeed").getValue(String::class.java)
                ),
                inviterAvatarPhotoBase64 = avatarB64,
                status = effectiveStatus,
                expiresAt = expiresAt,
                remainingUses = (maxUses - usedCount).coerceAtLeast(0),
                maxUses = maxUses,
                alreadyConnected = alreadyConnected,
                alreadyAcceptedByMe = alreadyAcceptedByMe,
                isSelfInvite = inviterUid == currentUid
            )
        )
    }

    private suspend fun acceptInvitationViaRtdb(
        currentUid: String,
        accepterName: String,
        cleanToken: String,
        cleanCode: String
    ): InviteAcceptResult {
        val db = getDatabase() ?: return InviteAcceptResult.Error(
            InviteErrorCode.NETWORK_ERROR,
            "Firebase database unavailable."
        )
        val parsed = ParsedInviteInput(token = cleanToken, referralCode = cleanCode)
        val tokenHash = resolveTokenHashInRtdb(db, parsed) ?: return InviteAcceptResult.Error(
            InviteErrorCode.INVALID_TOKEN,
            "Invitation not found or invalid."
        )
        val tokenRef = db.getReference("inviteTokens").child(tokenHash)
        val initialSnap = runCatching { tokenRef.get().await() }.getOrNull()
        if (initialSnap == null || !initialSnap.exists()) {
            return InviteAcceptResult.Error(InviteErrorCode.INVALID_TOKEN, "Invitation not found or invalid.")
        }

        val inviteId = initialSnap.child("inviteId").getValue(String::class.java).orEmpty()
        val inviterUid = initialSnap.child("inviterUid").getValue(String::class.java).orEmpty()
        if (inviteId.isBlank() || inviterUid.isBlank()) {
            return InviteAcceptResult.Error(InviteErrorCode.INVALID_TOKEN, "Invitation not found or invalid.")
        }
        if (inviterUid == currentUid) {
            return InviteAcceptResult.Error(InviteErrorCode.SELF_INVITE, "You cannot accept your own invitation.")
        }
        val blockedByInviter = runCatching {
            db.getReference("blocks").child(inviterUid).child(currentUid).get().await().exists()
        }.getOrDefault(false)
        val blockedByMe = inviterUid in repository.getBlockedContactIds() || runCatching {
            db.getReference("blocks").child(currentUid).child(inviterUid).get().await().exists()
        }.getOrDefault(false)
        if (blockedByInviter || blockedByMe) {
            return InviteAcceptResult.Error(InviteErrorCode.BLOCKED, "This invitation cannot be accepted.")
        }

        val alreadyRedeemed = runCatching {
            db.getReference("inviteUserRedemptions").child(currentUid).child(inviteId).get().await().exists()
        }.getOrDefault(false)
        if (alreadyRedeemed) {
            return InviteAcceptResult.Error(InviteErrorCode.ALREADY_ACCEPTED, "You have already accepted this invitation.")
        }

        val now = System.currentTimeMillis()
        var rejectCode: InviteErrorCode? = null
        var committedUsedCount = 0
        var committedStatus = InviteStatus.ACTIVE
        var referralCodeHash = ""
        var inviterName = "ZeroTrace User"
        var inviterUsername = ""
        var inviterAvatarSeed = inviterUid

        val txDeferred = kotlinx.coroutines.CompletableDeferred<Boolean>()
        tokenRef.runTransaction(object : Transaction.Handler {
            override fun doTransaction(currentData: MutableData): Transaction.Result {
                val map = currentData.value as? Map<*, *> ?: run {
                    rejectCode = InviteErrorCode.INVALID_TOKEN
                    return Transaction.abort()
                }
                val statusStr = map["status"] as? String ?: InviteStatus.ACTIVE.name
                val revokedAt = (map["revokedAt"] as? Number)?.toLong()
                val expiresAt = (map["expiresAt"] as? Number)?.toLong() ?: 0L
                val usedCount = (map["usedCount"] as? Number)?.toInt() ?: 0
                val maxUses = (map["maxUses"] as? Number)?.toInt() ?: 1
                val effective = InviteTokenUtils.resolveStatus(
                    status = runCatching { InviteStatus.valueOf(statusStr) }.getOrDefault(InviteStatus.ACTIVE),
                    revokedAt = revokedAt,
                    expiresAt = expiresAt,
                    usedCount = usedCount,
                    maxUses = maxUses,
                    now = now
                )
                when (effective) {
                    InviteStatus.REVOKED -> {
                        rejectCode = InviteErrorCode.REVOKED
                        return Transaction.abort()
                    }
                    InviteStatus.EXPIRED -> {
                        rejectCode = InviteErrorCode.EXPIRED
                        return Transaction.abort()
                    }
                    InviteStatus.USED -> {
                        rejectCode = InviteErrorCode.USAGE_LIMIT_REACHED
                        return Transaction.abort()
                    }
                    InviteStatus.ACTIVE -> Unit
                }

                val nextUsed = usedCount + 1
                val nextStatus = if (nextUsed >= maxUses) InviteStatus.USED else InviteStatus.ACTIVE
                committedUsedCount = nextUsed
                committedStatus = nextStatus
                referralCodeHash = (map["referralCodeHash"] as? String).orEmpty()
                inviterName = (map["inviterName"] as? String).orEmpty().ifBlank { "ZeroTrace User" }
                inviterUsername = (map["inviterUsername"] as? String).orEmpty()
                inviterAvatarSeed = PublicIdentityUtils.opaqueAvatarSeed(
                    inviterUid,
                    map["inviterAvatarSeed"] as? String
                )

                val mutableMap = currentData.value as? MutableMap<String, Any?> ?: HashMap()
                mutableMap["usedCount"] = nextUsed
                mutableMap["lastUsedAt"] = now
                mutableMap["status"] = nextStatus.name
                currentData.value = mutableMap
                return Transaction.success(currentData)
            }

            override fun onComplete(error: DatabaseError?, committed: Boolean, currentData: DataSnapshot?) {
                txDeferred.complete(committed && error == null)
            }
        })

        val committed = txDeferred.await()
        if (!committed) {
            return when (rejectCode) {
                InviteErrorCode.REVOKED -> InviteAcceptResult.Error(InviteErrorCode.REVOKED, "This invitation was revoked by the sender.")
                InviteErrorCode.EXPIRED -> InviteAcceptResult.Error(InviteErrorCode.EXPIRED, "This invitation has expired.")
                InviteErrorCode.USAGE_LIMIT_REACHED -> InviteAcceptResult.Error(InviteErrorCode.USAGE_LIMIT_REACHED, "This invitation has reached its usage limit.")
                else -> InviteAcceptResult.Error(InviteErrorCode.INVALID_TOKEN, "Unable to accept this invitation.")
            }
        }

        val safeAccepterName = accepterName.trim().ifBlank { "ZeroTrace User" }.take(80)
        val updates = mutableMapOf<String, Any?>(
            "inviteUserRedemptions/$currentUid/$inviteId" to mapOf(
                "inviteId" to inviteId,
                "inviterUid" to inviterUid,
                "acceptedAt" to now
            ),
            "inviteClaims/$inviterUid/$inviteId/$currentUid" to mapOf(
                "inviteId" to inviteId,
                "inviterUid" to inviterUid,
                "accepterUid" to currentUid,
                "accepterName" to safeAccepterName,
                "tokenHash" to tokenHash,
                "acceptedAt" to now
            ),
            "contacts/$currentUid/$inviterUid" to true
        )
        db.reference.updateChildren(updates).await()

        if (referralCodeHash.isNotBlank()) {
            runCatching {
                db.getReference("referralCodes").child(referralCodeHash).updateChildren(
                    mapOf(
                        "usedCount" to committedUsedCount,
                        "status" to committedStatus.name
                    )
                ).await()
            }
        }

        val contact = Contact(
            id = inviterUid,
            name = inviterName,
            phoneOrHandle = if (inviterUsername.isNotBlank()) "@$inviterUsername" else "Connected via Invite",
            statusMessage = "Connected via ZeroTrace Invite",
            avatarSeed = inviterAvatarSeed,
            isOnline = false,
            isSaved = true,
            isBlocked = false
        )
        repository.saveInvitedContactWithoutConversation(contact)
        consumePendingDeepLinkInvite()

        val avatarSnap = runCatching { db.getReference("avatars").child(inviterUid).get().await() }.getOrNull()
        val avatarB64 = avatarSnap?.child("photoBase64")?.getValue(String::class.java)?.trim().orEmpty()
        val photoPath = if (avatarB64.isNotBlank()) {
            LocalMediaManager.savePeerAvatarFromBase64(context, inviterUid, avatarB64)
        } else {
            null
        }
        return InviteAcceptResult.Connected(inviteId = inviteId, contact = contact, inviterPhotoPath = photoPath)
    }

    private suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): String {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw BackendRejectedException(InviteErrorCode.UNAUTHENTICATED, "Authentication required.")
        return user.getIdToken(forceRefresh).await().token
            ?: throw BackendRejectedException(InviteErrorCode.UNAUTHENTICATED, "Unable to obtain auth token.")
    }

    private suspend fun postJson(endpoint: String, payload: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            fun execute(token: String): Pair<Int, String> {
                val url = URL("${functionsBaseUrl.trimEnd('/')}/$endpoint")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    doOutput = true
                    useCaches = false
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Cache-Control", "no-store")
                }
                try {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { w ->
                        w.write(payload.toString())
                        w.flush()
                    }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.let {
                        BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
                    }.orEmpty()
                    return code to body
                } finally {
                    conn.disconnect()
                }
            }

            var token = getFirebaseIdToken(false)
            var (status, body) = execute(token)
            if (status == 401) {
                token = getFirebaseIdToken(true)
                val retry = execute(token)
                status = retry.first
                body = retry.second
            }

            if (status !in 200..299) {
                val json = runCatching { JSONObject(body) }.getOrNull()
                val errMsg = json?.optString("error")?.takeIf { it.isNotBlank() }
                val errCodeStr = json?.optString("code")?.takeIf { it.isNotBlank() }
                val existingId = json?.optString("existingInviteId")?.takeIf { it.isNotBlank() }
                if (status == 404 && errCodeStr.isNullOrBlank()) {
                    throw BackendUnavailableException(errMsg ?: "Invite endpoint unavailable (HTTP 404).")
                }
                val mappedCode = runCatching { InviteErrorCode.valueOf(errCodeStr.orEmpty()) }
                    .getOrElse {
                        when (status) {
                            401 -> InviteErrorCode.UNAUTHENTICATED
                            403 -> InviteErrorCode.BLOCKED
                            409 -> InviteErrorCode.ALREADY_ACCEPTED
                            410 -> InviteErrorCode.EXPIRED
                            429 -> InviteErrorCode.RATE_LIMITED
                            else -> InviteErrorCode.INVALID_TOKEN
                        }
                    }
                throw BackendRejectedException(
                    code = mappedCode,
                    message = errMsg ?: "Invitation request failed (HTTP $status).",
                    existingInviteId = existingId
                )
            }

            if (body.isBlank()) JSONObject() else JSONObject(body)
        }

    // --- Sharing & Clipboard Helpers ---

    fun copyInviteLink(record: InvitationRecord) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("ZeroTrace Invitation Link", record.inviteUrl))
    }

    fun copyReferralCode(code: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm?.setPrimaryClip(ClipData.newPlainText("ZeroTrace Referral Code", code))
    }

    fun isPlayStoreAvailable(): Boolean = isPackageInstalled("com.android.vending")

    fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    fun buildShareMessage(
        record: InvitationRecord,
        includePlayStoreInstall: Boolean = true
    ): String = buildString {
        append("${record.inviterName} invited you to connect privately on ZeroTrace.\n\n")
        append("Open invitation link:\n${record.inviteUrl}\n")
        append("Referral code: ${record.referralCode}\n")
        if (includePlayStoreInstall) {
            append("\nGet ZeroTrace on Google Play:\n")
            append(InviteTokenUtils.buildPlayStoreInstallUrl(record.token, record.referralCode))
        }
    }

    fun shareInvitation(
        record: InvitationRecord,
        channel: InviteShareChannel = InviteShareChannel.SYSTEM_CHOOSER,
        includePlayStoreInstall: Boolean = true
    ) {
        val message = buildShareMessage(record, includePlayStoreInstall)
        val subject = "Join me privately on ZeroTrace"

        when (channel) {
            InviteShareChannel.SMS -> {
                val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("smsto:")
                    putExtra("sms_body", message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (smsIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(smsIntent)
                } else {
                    launchSystemChooser(message, subject)
                }
            }
            InviteShareChannel.EMAIL -> {
                val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:")
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (emailIntent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(emailIntent)
                } else {
                    launchSystemChooser(message, subject)
                }
            }
            InviteShareChannel.WHATSAPP, InviteShareChannel.TELEGRAM -> {
                val pkg = channel.packageName
                if (pkg != null && isPackageInstalled(pkg)) {
                    val targeted = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        setPackage(pkg)
                        putExtra(Intent.EXTRA_TEXT, message)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(targeted) }
                        .onFailure { launchSystemChooser(message, subject) }
                } else {
                    launchSystemChooser(message, subject)
                }
            }
            InviteShareChannel.SYSTEM_CHOOSER -> launchSystemChooser(message, subject)
        }
    }

    fun sendSmsInviteToPhone(phoneNumber: String, record: InvitationRecord, includePlayStoreInstall: Boolean = true) {
        val message = buildShareMessage(record, includePlayStoreInstall)
        val cleanPhone = phoneNumber.trim()
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:${Uri.encode(cleanPhone)}")
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
        } else {
            launchSystemChooser(message, "Join me privately on ZeroTrace")
        }
    }

    private fun launchSystemChooser(message: String, subject: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, message)
        }
        val chooser = Intent.createChooser(sendIntent, "Invite Friends to ZeroTrace").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
