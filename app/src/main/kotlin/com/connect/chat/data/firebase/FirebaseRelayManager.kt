package com.connect.chat.data.firebase

import android.content.Context
import android.util.Log
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.AbuseReport
import com.connect.chat.data.local.models.AnnouncementLevel
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.DiscoverySearchChannel
import com.connect.chat.data.local.models.GroupCallBannerInfo
import com.connect.chat.data.local.models.GroupCallSignalEvent
import com.connect.chat.data.local.models.GroupCallStatus
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.MAX_GROUP_CALL_PARTICIPANTS
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.ProfilePhotoVisibility
import com.connect.chat.data.local.models.ReportStatus
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.connect.chat.data.local.models.SubscriptionPlan
import com.connect.chat.data.local.models.SubscriptionSource
import com.connect.chat.data.local.models.SubscriptionStatus
import com.connect.chat.data.local.models.SystemConfig
import com.connect.chat.data.local.models.SystemFeature
import com.connect.chat.data.local.models.UserMetadataStats
import com.connect.chat.data.local.models.UserModerationState
import com.connect.chat.data.local.models.UserSubscription
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class IncomingCallEvent(
    val callId: String,
    val callerId: String,
    val callerName: String,
    val callType: CallType,
    val callerHandle: String = ""
)

data class LiveTextDraft(
    val senderId: String,
    val senderName: String,
    val conversationId: String,
    val text: String,
    val timestamp: Long
)

data class AdminRegisteredUser(
    val uid: String,
    val name: String,
    val email: String,
    val phoneNumber: String,
    val connectId: String,
    val statusMessage: String,
    val avatarSeed: String,
    val isOnline: Boolean,
    val lastSeen: Long
)

data class AdminActivityEvent(
    val id: String,
    val uid: String,
    val userName: String,
    val userHandle: String,
    val action: String,
    val detail: String,
    val timestamp: Long
)

data class ContactPresence(
    val isOnline: Boolean,
    val lastSeen: Long = 0L
)

/**
 * FirebaseRelayManager handles real-time transit message delivery, user discovery,
 * presence, and WebRTC call signaling.
 *
 * Privacy Guarantee:
 * Messages are dispatched to Firebase '/transit/{recipientId}/{messageId}'.
 * As soon as the recipient receives the message, it is written to the local SQLite database
 * on the device, and the Firebase record is permanently pruned/deleted immediately.
 */
class FirebaseRelayManager(
    private val context: Context,
    private val repository: LocalChatRepository,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO)
) {
    private val TAG = "FirebaseRelay"

    private var database: FirebaseDatabase? = null
    private var usersRef: DatabaseReference? = null
    private var transitRef: DatabaseReference? = null
    private var presenceRef: DatabaseReference? = null
    private var callsRef: DatabaseReference? = null
    private var liveRef: DatabaseReference? = null
    private var activityRef: DatabaseReference? = null
    private var blocksRef: DatabaseReference? = null
    private var contactsRef: DatabaseReference? = null
    private var savedContactsRef: DatabaseReference? = null
    private var avatarsRef: DatabaseReference? = null
    private var subscriptionsRef: DatabaseReference? = null
    private var moderationRef: DatabaseReference? = null
    private var reportsRef: DatabaseReference? = null
    private var systemConfigRef: DatabaseReference? = null
    private var userStatsRef: DatabaseReference? = null
    private var discoveryIndexRef: DatabaseReference? = null
    private var discoveryStatusRef: DatabaseReference? = null
    private var groupCallSignalsRef: DatabaseReference? = null
    private var userGroupActiveCallsRef: DatabaseReference? = null

    @Volatile
    private var functionsBaseUrl: String = FirebaseTransitConfig().functionsBaseUrl

    private val _searchRevision = MutableStateFlow(0L)
    val searchRevision = _searchRevision.asStateFlow()

    private val _connectionStatus = MutableStateFlow(FirebaseConnectionStatus.CONNECTING)
    val connectionStatus = _connectionStatus.asStateFlow()

    private val _incomingCall = MutableStateFlow<IncomingCallEvent?>(null)
    val incomingCall = _incomingCall.asStateFlow()

    private val _incomingGroupCall = MutableStateFlow<GroupCallSignalEvent?>(null)
    val incomingGroupCall = _incomingGroupCall.asStateFlow()

    private val _activeGroupCallBanners = MutableStateFlow<Map<String, GroupCallBannerInfo>>(emptyMap())
    val activeGroupCallBanners = _activeGroupCallBanners.asStateFlow()

    private val _incomingLiveDrafts = MutableStateFlow<Map<String, LiveTextDraft>>(emptyMap())
    val incomingLiveDrafts = _incomingLiveDrafts.asStateFlow()

    private val _adminUsers = MutableStateFlow<List<AdminRegisteredUser>>(emptyList())
    val adminUsers = _adminUsers.asStateFlow()

    private val _adminActivity = MutableStateFlow<List<AdminActivityEvent>>(emptyList())
    val adminActivity = _adminActivity.asStateFlow()

    private val _adminDashboardError = MutableStateFlow<String?>(null)
    val adminDashboardError = _adminDashboardError.asStateFlow()

    private val _adminSubscriptions = MutableStateFlow<Map<String, UserSubscription>>(emptyMap())
    val adminSubscriptions = _adminSubscriptions.asStateFlow()

    private val _adminModerationStates = MutableStateFlow<Map<String, UserModerationState>>(emptyMap())
    val adminModerationStates = _adminModerationStates.asStateFlow()

    private val _adminReports = MutableStateFlow<List<AbuseReport>>(emptyList())
    val adminReports = _adminReports.asStateFlow()

    private val _adminUserStats = MutableStateFlow<Map<String, UserMetadataStats>>(emptyMap())
    val adminUserStats = _adminUserStats.asStateFlow()

    private val _currentUserSubscription = MutableStateFlow(UserSubscription())
    val currentUserSubscription = _currentUserSubscription.asStateFlow()

    private val _currentUserModeration = MutableStateFlow(UserModerationState())
    val currentUserModeration = _currentUserModeration.asStateFlow()

    private val _systemConfig = MutableStateFlow(SystemConfig())
    val systemConfig = _systemConfig.asStateFlow()

    fun isBlockedBySystemDisable(): Boolean =
        _systemConfig.value.maintenanceMode && !isCurrentUserSuperAdmin

    fun isFeatureEnabled(feature: SystemFeature): Boolean =
        isCurrentUserSuperAdmin || _systemConfig.value.isFeatureEnabled(feature)

    private fun handleSystemConfigUpdated(config: SystemConfig) {
        _systemConfig.value = config
        if (isCurrentUserSuperAdmin) return
        if (config.maintenanceMode) {
            _incomingCall.value = null
            _incomingGroupCall.value = null
            _activeGroupCallBanners.value = emptyMap()
            _incomingLiveDrafts.value = emptyMap()
            if (ConnectApp.isInitialized) {
                ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
                ConnectApp.instance.notificationManager.dismissIncomingGroupCallAlert()
            }
            ConnectBackgroundService.stop(context)
            return
        }
        if (!config.callsEnabled || (!config.videoCallsEnabled && _incomingCall.value?.callType == CallType.VIDEO)) {
            _incomingCall.value = null
            if (ConnectApp.isInitialized) {
                ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
            }
        }
        if (!config.callsEnabled || (!config.videoCallsEnabled && _incomingGroupCall.value?.callType == GroupCallType.VIDEO)) {
            _incomingGroupCall.value = null
            if (ConnectApp.isInitialized) {
                ConnectApp.instance.notificationManager.dismissIncomingGroupCallAlert()
            }
        }
        if (!config.liveTypingEnabled) {
            _incomingLiveDrafts.value = emptyMap()
        }
    }

    private val _forcedDisconnectEvent = MutableStateFlow<Long?>(null)
    val forcedDisconnectEvent = _forcedDisconnectEvent.asStateFlow()

    private val _contactPresence = MutableStateFlow<Map<String, ContactPresence>>(emptyMap())
    val contactPresence = _contactPresence.asStateFlow()

    private val _contactAvatarPhotos = MutableStateFlow<Map<String, String>>(emptyMap())
    val contactAvatarPhotos = _contactAvatarPhotos.asStateFlow()

    private val contactPresenceListeners = mutableMapOf<String, Pair<DatabaseReference, ValueEventListener>>()
    private val contactAvatarListeners = mutableMapOf<String, Pair<DatabaseReference, ValueEventListener>>()
    private val contactAvatarUpdatedAt = ConcurrentHashMap<String, Long>()

    @Volatile
    private var isCurrentUserSuperAdmin = false

    private var currentUserId: String = ""
    private var currentUserName: String = "ZeroTrace User"
    private var currentUserHandle: String = ""
    private var currentUserEmail: String = ""
    private var currentUserPhone: String = ""
    private var currentUserStatus: String = "🔒 Storing chats strictly on this device"
    private var currentUserAvatarSeed: String = ""
    private var sessionStartedAt: Long = System.currentTimeMillis()

    private val controlPrefs by lazy {
        context.getSharedPreferences("connect_control_prefs", Context.MODE_PRIVATE)
    }

    private val revokedMessageIds = Collections.synchronizedSet(mutableSetOf<String>())

    private var transitListener: ChildEventListener? = null
    private var transitInboxRef: DatabaseReference? = null
    private var liveListener: ValueEventListener? = null
    private var liveInboxRef: DatabaseReference? = null
    private var callsListener: ChildEventListener? = null
    private var callsQueryRef: com.google.firebase.database.Query? = null
    private var connectedListener: ValueEventListener? = null
    private var userSubscriptionListener: ValueEventListener? = null
    private var userSubscriptionRef: DatabaseReference? = null
    private var userModerationListener: ValueEventListener? = null
    private var userModerationRef: DatabaseReference? = null
    private var systemConfigListener: ValueEventListener? = null
    private var groupCallSignalsListener: ValueEventListener? = null
    private var groupCallSignalsUserRef: DatabaseReference? = null
    private var groupActiveCallsListener: ValueEventListener? = null
    private var groupActiveCallsUserRef: DatabaseReference? = null

    private var adminUsersListener: ValueEventListener? = null
    private var adminPresenceListener: ValueEventListener? = null
    private var adminActivityListener: ValueEventListener? = null
    private var adminActivityQuery: com.google.firebase.database.Query? = null
    private var adminSubscriptionsListener: ValueEventListener? = null
    private var adminModerationListener: ValueEventListener? = null
    private var adminReportsListener: ValueEventListener? = null
    private var adminReportsQuery: com.google.firebase.database.Query? = null
    private var adminUserStatsListener: ValueEventListener? = null
    private var cachedUsersSnapshot: DataSnapshot? = null
    private var cachedPresenceSnapshot: DataSnapshot? = null

    fun initialize(customDbUrl: String? = null) {
        scope.launch {
            ensureDatabaseInitialized(customDbUrl)
        }
    }

    @Synchronized
    private fun ensureDatabaseInitialized(customDbUrl: String? = null): Boolean {
        if (database != null && usersRef != null && transitRef != null && presenceRef != null && callsRef != null && liveRef != null && activityRef != null && blocksRef != null && contactsRef != null && savedContactsRef != null && avatarsRef != null && subscriptionsRef != null && moderationRef != null && reportsRef != null && systemConfigRef != null && userStatsRef != null && discoveryIndexRef != null && discoveryStatusRef != null) {
            return true
        }
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }

            val app = FirebaseApp.getInstance()
            val configuredUrl = customDbUrl
                ?: app.options.databaseUrl?.takeIf { it.isNotBlank() }
                ?: "https://connect-cd680-default-rtdb.asia-southeast1.firebasedatabase.app"

            val db = FirebaseDatabase.getInstance(app, configuredUrl)
            database = db
            usersRef = db.getReference("users")
            transitRef = db.getReference("transit")
            presenceRef = db.getReference("presence")
            callsRef = db.getReference("calls")
            liveRef = db.getReference("live")
            activityRef = db.getReference("activity")
            blocksRef = db.getReference("blocks")
            contactsRef = db.getReference("contacts")
            savedContactsRef = db.getReference("savedContacts")
            avatarsRef = db.getReference("avatars")
            subscriptionsRef = db.getReference("subscriptions")
            moderationRef = db.getReference("moderation")
            reportsRef = db.getReference("reports")
            systemConfigRef = db.getReference("system/config")
            userStatsRef = db.getReference("userStats")
            discoveryIndexRef = db.getReference("discoveryIndex")
            discoveryStatusRef = db.getReference("discoveryStatus")
            groupCallSignalsRef = db.getReference("groupCallSignals")
            userGroupActiveCallsRef = db.getReference("userGroupActiveCalls")

            if (_connectionStatus.value != FirebaseConnectionStatus.CONNECTED) {
                _connectionStatus.value = FirebaseConnectionStatus.CONNECTING
            }
            true
        } catch (e: Throwable) {
            Log.w(TAG, "Firebase init warning: ${e.message}")
            _connectionStatus.value = FirebaseConnectionStatus.OFFLINE_STANDBY
            false
        }
    }

    fun onUserAuthenticated(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String = "",
        phoneNumber: String = "",
        statusMessage: String = "🔒 Storing chats strictly on this device",
        avatarSeed: String = uid,
        isSuperAdmin: Boolean = false
    ) {
        scope.launch {
            if (!ensureDatabaseInitialized()) {
                return@launch
            }
            val cleanEmail = email.trim().lowercase()
            val cleanPhone = phoneNumber.trim().replace(" ", "").replace("-", "")
            val cleanStatus = statusMessage.trim().ifBlank { "🔒 Storing chats strictly on this device" }
            val cleanAvatarSeed = avatarSeed.trim().ifBlank { uid }

            if (isSuperAdmin) {
                if (currentUserId == uid && isCurrentUserSuperAdmin && adminUsersListener != null) {
                    return@launch
                }
                detachListeners()
                isCurrentUserSuperAdmin = true
                currentUserId = uid
                currentUserName = name
                currentUserHandle = phoneOrHandle
                currentUserEmail = cleanEmail
                currentUserPhone = cleanPhone
                currentUserStatus = cleanStatus
                currentUserAvatarSeed = cleanAvatarSeed
                startSuperAdminObservers()
                return@launch
            }

            if (currentUserId == uid && !isCurrentUserSuperAdmin && transitListener != null) {
                currentUserName = name
                currentUserHandle = phoneOrHandle
                currentUserEmail = cleanEmail
                currentUserPhone = cleanPhone
                currentUserStatus = cleanStatus
                currentUserAvatarSeed = cleanAvatarSeed
                publishUserDirectoryEntry(uid, name, phoneOrHandle, cleanEmail, cleanPhone, cleanStatus, cleanAvatarSeed)
                logUserActivity("PROFILE_UPDATED", "Updated profile ($name)")
                return@launch
            }

            detachListeners()
            isCurrentUserSuperAdmin = false
            currentUserId = uid
            currentUserName = name
            currentUserHandle = phoneOrHandle
            currentUserEmail = cleanEmail
            currentUserPhone = cleanPhone
            currentUserStatus = cleanStatus
            currentUserAvatarSeed = cleanAvatarSeed
            sessionStartedAt = System.currentTimeMillis()

            publishUserDirectoryEntry(uid, name, phoneOrHandle, cleanEmail, cleanPhone, cleanStatus, cleanAvatarSeed)
            pullRemoteDiscoverabilityIfPresent(uid)
            pullRemoteAvatarVisibilityIfPresent(uid)
            pullAndSyncContactsAndBlocks(uid)
            setupPresence()
            listenForUserControlState(uid)
            listenForTransitMessages()
            listenForLiveText()
            listenForIncomingCalls()
            listenForGroupCallStreams()
            logUserActivity("SIGNED_IN", "Started ZeroTrace session")
        }
    }

    fun onUserSignedOut() {
        if (currentUserId.isNotEmpty() && !isCurrentUserSuperAdmin) {
            logUserActivity("SIGNED_OUT", "Signed out of ZeroTrace")
            try {
                presenceRef?.child(currentUserId)?.child("online")?.setValue(false)
                presenceRef?.child(currentUserId)?.child("lastSeen")?.setValue(System.currentTimeMillis())
            } catch (_: Exception) {}
        }
        detachListeners()
        isCurrentUserSuperAdmin = false
        currentUserId = ""
        currentUserEmail = ""
        currentUserPhone = ""
        _incomingLiveDrafts.value = emptyMap()
        _incomingCall.value = null
        _incomingGroupCall.value = null
        _activeGroupCallBanners.value = emptyMap()
        _connectionStatus.value = FirebaseConnectionStatus.DISCONNECTED
        ConnectBackgroundService.stop(context)
    }

    suspend fun deleteCurrentUserFromFirebase(uid: String) {
        if (!ensureDatabaseInitialized()) {
            throw IllegalStateException("Unable to reach Firebase server to delete account data.")
        }
        detachListeners()
        var criticalFailure: Throwable? = null
        suspend fun deleteNode(ref: DatabaseReference?, critical: Boolean = true) {
            if (ref == null) return
            try {
                ref.removeValue().await()
            } catch (e: Exception) {
                Log.w(TAG, "Error deleting RTDB node ${ref.key}: ${e.message}")
                if (critical && criticalFailure == null) {
                    criticalFailure = e
                }
            }
        }

        deleteNode(usersRef?.child(uid), critical = true)
        deleteNode(presenceRef?.child(uid), critical = true)
        deleteNode(transitRef?.child(uid), critical = false)
        deleteNode(liveRef?.child(uid), critical = false)
        deleteNode(blocksRef?.child(uid), critical = false)
        deleteNode(contactsRef?.child(uid), critical = false)
        deleteNode(savedContactsRef?.child(uid), critical = false)
        deleteNode(avatarsRef?.child(uid), critical = false)
        deleteNode(userStatsRef?.child(uid), critical = false)
        deleteNode(database?.getReference("userInvites")?.child(uid), critical = false)
        deleteNode(database?.getReference("userActiveRecipientInvites")?.child(uid), critical = false)

        val prevTokens = controlPrefs.getStringSet("discovery_tokens_$uid", emptySet()).orEmpty()
        for (token in prevTokens) {
            runCatching { discoveryIndexRef?.child(token)?.removeValue()?.await() }
        }
        deleteNode(discoveryStatusRef?.child(uid), critical = true)

        if (criticalFailure != null) {
            throw IllegalStateException(
                "Unable to remove remote directory data. Please check your connection and try again.",
                criticalFailure
            )
        }

        controlPrefs.edit()
            .remove("discovery_tokens_$uid")
            .remove("last_force_disconnect_$uid")
            .apply()

        isCurrentUserSuperAdmin = false
        currentUserId = ""
        currentUserEmail = ""
        currentUserPhone = ""
        currentUserHandle = ""
        _incomingLiveDrafts.value = emptyMap()
        _incomingCall.value = null
        _incomingGroupCall.value = null
        _activeGroupCallBanners.value = emptyMap()
        _currentUserSubscription.value = UserSubscription()
        _currentUserModeration.value = UserModerationState()
        _connectionStatus.value = FirebaseConnectionStatus.DISCONNECTED
        ConnectBackgroundService.stop(context)
    }

    private fun detachListeners() {
        try {
            transitListener?.let { listener -> transitInboxRef?.removeEventListener(listener) }
            liveListener?.let { listener -> liveInboxRef?.removeEventListener(listener) }
            callsListener?.let { listener -> callsQueryRef?.removeEventListener(listener) }
            groupCallSignalsListener?.let { listener -> groupCallSignalsUserRef?.removeEventListener(listener) }
            groupActiveCallsListener?.let { listener -> groupActiveCallsUserRef?.removeEventListener(listener) }
            connectedListener?.let { listener -> database?.getReference(".info/connected")?.removeEventListener(listener) }
            userSubscriptionListener?.let { listener -> userSubscriptionRef?.removeEventListener(listener) }
            userModerationListener?.let { listener -> userModerationRef?.removeEventListener(listener) }
            systemConfigListener?.let { listener -> systemConfigRef?.removeEventListener(listener) }
            adminUsersListener?.let { listener -> usersRef?.removeEventListener(listener) }
            adminPresenceListener?.let { listener -> presenceRef?.removeEventListener(listener) }
            adminActivityListener?.let { listener -> adminActivityQuery?.removeEventListener(listener) }
            adminSubscriptionsListener?.let { listener -> subscriptionsRef?.removeEventListener(listener) }
            adminModerationListener?.let { listener -> moderationRef?.removeEventListener(listener) }
            adminReportsListener?.let { listener -> adminReportsQuery?.removeEventListener(listener) }
            adminUserStatsListener?.let { listener -> userStatsRef?.removeEventListener(listener) }
        } catch (_: Exception) {}
        transitListener = null
        liveListener = null
        liveInboxRef = null
        callsListener = null
        groupCallSignalsListener = null
        groupCallSignalsUserRef = null
        groupActiveCallsListener = null
        groupActiveCallsUserRef = null
        connectedListener = null
        userSubscriptionListener = null
        userSubscriptionRef = null
        userModerationListener = null
        userModerationRef = null
        systemConfigListener = null
        adminUsersListener = null
        adminPresenceListener = null
        adminActivityListener = null
        adminActivityQuery = null
        adminSubscriptionsListener = null
        adminModerationListener = null
        adminReportsListener = null
        adminReportsQuery = null
        adminUserStatsListener = null
        cachedUsersSnapshot = null
        cachedPresenceSnapshot = null
        _adminUsers.value = emptyList()
        _adminActivity.value = emptyList()
        _adminSubscriptions.value = emptyMap()
        _adminModerationStates.value = emptyMap()
        _adminReports.value = emptyList()
        _adminUserStats.value = emptyMap()
        _adminDashboardError.value = null
        detachContactPresenceListeners()
        detachContactAvatarListeners()
    }

    private fun detachContactPresenceListeners() {
        contactPresenceListeners.values.forEach { (ref, listener) ->
            runCatching { ref.removeEventListener(listener) }
        }
        contactPresenceListeners.clear()
        _contactPresence.value = emptyMap()
    }

    private fun detachContactAvatarListeners() {
        contactAvatarListeners.values.forEach { (ref, listener) ->
            runCatching { ref.removeEventListener(listener) }
        }
        contactAvatarListeners.clear()
        contactAvatarUpdatedAt.clear()
        _contactAvatarPhotos.value = emptyMap()
    }

    fun observeContactsAvatars(contacts: List<Contact>) {
        if (currentUserId.isBlank() || isCurrentUserSuperAdmin) return
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            val aRef = avatarsRef ?: return@launch

            contacts.filter { it.isBlocked }.forEach { blocked ->
                LocalMediaManager.deletePeerAvatar(context, blocked.id)
                contactAvatarUpdatedAt.remove(blocked.id)
                _contactAvatarPhotos.value -= blocked.id
            }

            val targetIds = contacts
                .asSequence()
                .filter { !it.isBlocked && it.id != currentUserId && !isDemoContact(it.id) }
                .map { it.id }
                .toSet()

            val toRemove = contactAvatarListeners.keys.filter { it !in targetIds }
            toRemove.forEach { cid ->
                contactAvatarListeners.remove(cid)?.let { (ref, listener) ->
                    runCatching { ref.removeEventListener(listener) }
                }
                contactAvatarUpdatedAt.remove(cid)
                _contactAvatarPhotos.value -= cid
            }

            targetIds.forEach { cid ->
                if (!contactAvatarListeners.containsKey(cid)) {
                    val ref = aRef.child(cid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            scope.launch {
                                val visibility = snapshot.child("visibility").getValue(String::class.java)
                                    ?: ProfilePhotoVisibility.NOBODY.name
                                val base64 = snapshot.child("photoBase64").getValue(String::class.java)
                                val updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L

                                if (!snapshot.exists() || visibility == ProfilePhotoVisibility.NOBODY.name || base64.isNullOrBlank()) {
                                    LocalMediaManager.deletePeerAvatar(context, cid)
                                    contactAvatarUpdatedAt.remove(cid)
                                    _contactAvatarPhotos.value -= cid
                                    return@launch
                                }

                                val existingPath = LocalMediaManager.getExistingPeerAvatarPath(context, cid)
                                val cachedTs = contactAvatarUpdatedAt[cid]
                                if (existingPath != null && cachedTs == updatedAt && updatedAt > 0L) {
                                    _contactAvatarPhotos.value += (cid to existingPath)
                                    return@launch
                                }

                                val saved = LocalMediaManager.savePeerAvatarFromBase64(context, cid, base64)
                                if (saved != null) {
                                    contactAvatarUpdatedAt[cid] = updatedAt
                                    _contactAvatarPhotos.value += (cid to saved)
                                }
                            }
                        }

                        override fun onCancelled(error: DatabaseError) {
                            // Permission denied when peer switches to NOBODY, removes contact, or blocks us -> purge cached avatar immediately
                            LocalMediaManager.deletePeerAvatar(context, cid)
                            contactAvatarUpdatedAt.remove(cid)
                            _contactAvatarPhotos.value -= cid
                        }
                    }
                    contactAvatarListeners[cid] = ref to listener
                    ref.addValueEventListener(listener)
                }
            }
        }
    }

    fun observeContactsPresence(contacts: List<Contact>) {
        if (currentUserId.isBlank() || isCurrentUserSuperAdmin) return
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            val pRef = presenceRef ?: return@launch
            val targetIds = contacts
                .asSequence()
                .filter { it.isSaved && !it.isBlocked && it.id != currentUserId && !isDemoContact(it.id) }
                .map { it.id }
                .toSet()

            // Remove stale listeners
            val toRemove = contactPresenceListeners.keys.filter { it !in targetIds }
            toRemove.forEach { cid ->
                contactPresenceListeners.remove(cid)?.let { (ref, listener) ->
                    runCatching { ref.removeEventListener(listener) }
                }
                _contactPresence.value -= cid
            }

            // Add missing listeners
            targetIds.forEach { cid ->
                if (!contactPresenceListeners.containsKey(cid)) {
                    val ref = pRef.child(cid)
                    val listener = object : ValueEventListener {
                        override fun onDataChange(snapshot: DataSnapshot) {
                            if (!snapshot.exists()) {
                                _contactPresence.value -= cid
                                return
                            }
                            val online = snapshot.child("online").getValue(Boolean::class.java) ?: false
                            val lastSeen = snapshot.child("lastSeen").getValue(Long::class.java) ?: 0L
                            _contactPresence.value += (cid to ContactPresence(isOnline = online, lastSeen = lastSeen))
                        }

                        override fun onCancelled(error: DatabaseError) {
                            Log.w(TAG, "Presence listener cancelled for $cid: ${error.message}")
                        }
                    }
                    contactPresenceListeners[cid] = ref to listener
                    ref.addValueEventListener(listener)
                }
            }
        }
    }

    private fun startSuperAdminObservers() {
        if (!isCurrentUserSuperAdmin) return
        _adminDashboardError.value = null

        val connectedRef = database?.getReference(".info/connected")
        if (connectedRef != null) {
            val cListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val connected = snapshot.getValue(Boolean::class.java) ?: false
                    _connectionStatus.value = if (connected) {
                        FirebaseConnectionStatus.CONNECTED
                    } else {
                        FirebaseConnectionStatus.CONNECTING
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    _connectionStatus.value = FirebaseConnectionStatus.OFFLINE_STANDBY
                }
            }
            connectedListener = cListener
            connectedRef.addValueEventListener(cListener)
        }

        val uListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                cachedUsersSnapshot = snapshot
                rebuildAdminUsersList()
            }

            override fun onCancelled(error: DatabaseError) {
                _adminDashboardError.value = "Users read blocked: ${error.message}"
            }
        }
        adminUsersListener = uListener
        usersRef?.addValueEventListener(uListener)

        val pListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                cachedPresenceSnapshot = snapshot
                rebuildAdminUsersList()
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Admin presence observer error: ${error.message}")
            }
        }
        adminPresenceListener = pListener
        presenceRef?.addValueEventListener(pListener)

        val query = activityRef?.orderByChild("timestamp")?.limitToLast(250)
        adminActivityQuery = query
        val aListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                _adminActivity.value = parseAdminActivitySnapshot(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                _adminDashboardError.value = "Activity read blocked: ${error.message}"
            }
        }
        adminActivityListener = aListener
        query?.addValueEventListener(aListener)

        val subListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, UserSubscription>()
                for (child in snapshot.children) {
                    val uid = child.key ?: continue
                    map[uid] = parseUserSubscriptionSnapshot(uid, child)
                }
                _adminSubscriptions.value = map
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Admin subscriptions observer error: ${error.message}")
            }
        }
        adminSubscriptionsListener = subListener
        subscriptionsRef?.addValueEventListener(subListener)

        val modListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, UserModerationState>()
                for (child in snapshot.children) {
                    val uid = child.key ?: continue
                    map[uid] = parseUserModerationSnapshot(uid, child)
                }
                _adminModerationStates.value = map
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Admin moderation observer error: ${error.message}")
            }
        }
        adminModerationListener = modListener
        moderationRef?.addValueEventListener(modListener)

        val repQuery = reportsRef?.orderByChild("createdAt")?.limitToLast(250)
        adminReportsQuery = repQuery
        val repListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                _adminReports.value = parseAdminReportsSnapshot(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Admin reports observer error: ${error.message}")
            }
        }
        adminReportsListener = repListener
        repQuery?.addValueEventListener(repListener)

        val statsListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val map = mutableMapOf<String, UserMetadataStats>()
                for (child in snapshot.children) {
                    val uid = child.key ?: continue
                    map[uid] = parseUserStatsSnapshot(child)
                }
                _adminUserStats.value = map
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Admin stats observer error: ${error.message}")
            }
        }
        adminUserStatsListener = statsListener
        userStatsRef?.addValueEventListener(statsListener)

        val sysListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                _systemConfig.value = parseSystemConfigSnapshot(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                Log.w(TAG, "Admin system config observer error: ${error.message}")
            }
        }
        systemConfigListener = sysListener
        systemConfigRef?.addValueEventListener(sysListener)
    }

    fun refreshSuperAdminDashboard() {
        if (!isCurrentUserSuperAdmin) return
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            _adminDashboardError.value = null
            runCatching {
                cachedUsersSnapshot = usersRef?.get()?.await()
                cachedPresenceSnapshot = presenceRef?.get()?.await()
                rebuildAdminUsersList()
                val actSnap = activityRef?.orderByChild("timestamp")?.limitToLast(250)?.get()?.await()
                if (actSnap != null) {
                    _adminActivity.value = parseAdminActivitySnapshot(actSnap)
                }
                subscriptionsRef?.get()?.await()?.let { snap ->
                    val map = mutableMapOf<String, UserSubscription>()
                    for (child in snap.children) {
                        val uid = child.key ?: continue
                        map[uid] = parseUserSubscriptionSnapshot(uid, child)
                    }
                    _adminSubscriptions.value = map
                }
                moderationRef?.get()?.await()?.let { snap ->
                    val map = mutableMapOf<String, UserModerationState>()
                    for (child in snap.children) {
                        val uid = child.key ?: continue
                        map[uid] = parseUserModerationSnapshot(uid, child)
                    }
                    _adminModerationStates.value = map
                }
                reportsRef?.orderByChild("createdAt")?.limitToLast(250)?.get()?.await()?.let { snap ->
                    _adminReports.value = parseAdminReportsSnapshot(snap)
                }
                userStatsRef?.get()?.await()?.let { snap ->
                    val map = mutableMapOf<String, UserMetadataStats>()
                    for (child in snap.children) {
                        val uid = child.key ?: continue
                        map[uid] = parseUserStatsSnapshot(child)
                    }
                    _adminUserStats.value = map
                }
                systemConfigRef?.get()?.await()?.let { snap ->
                    _systemConfig.value = parseSystemConfigSnapshot(snap)
                }
            }.onFailure { err ->
                _adminDashboardError.value = err.localizedMessage ?: "Failed to refresh Super Admin data."
            }
        }
    }

    private fun listenForUserControlState(uid: String) {
        if (uid.isBlank() || isCurrentUserSuperAdmin) return

        val subRef = subscriptionsRef?.child(uid)
        if (subRef != null) {
            userSubscriptionRef = subRef
            val sListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    _currentUserSubscription.value = parseUserSubscriptionSnapshot(uid, snapshot)
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Subscription listener cancelled: ${error.message}")
                }
            }
            userSubscriptionListener = sListener
            subRef.addValueEventListener(sListener)
        }

        val modRef = moderationRef?.child(uid)
        if (modRef != null) {
            userModerationRef = modRef
            val mListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val state = parseUserModerationSnapshot(uid, snapshot)
                    _currentUserModeration.value = state
                    val lastHandled = controlPrefs.getLong("last_force_disconnect_$uid", 0L)
                    if (state.forceDisconnectAt > sessionStartedAt && state.forceDisconnectAt > lastHandled) {
                        controlPrefs.edit().putLong("last_force_disconnect_$uid", state.forceDisconnectAt).apply()
                        _forcedDisconnectEvent.value = state.forceDisconnectAt
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Moderation listener cancelled: ${error.message}")
                }
            }
            userModerationListener = mListener
            modRef.addValueEventListener(mListener)
        }

        val sysRef = systemConfigRef
        if (sysRef != null) {
            val sysListener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    handleSystemConfigUpdated(parseSystemConfigSnapshot(snapshot))
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "System config listener cancelled: ${error.message}")
                }
            }
            systemConfigListener = sysListener
            sysRef.addValueEventListener(sysListener)
        }
    }

    fun refreshCurrentUserControlState() {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin) return
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            runCatching {
                subscriptionsRef?.child(uid)?.get()?.await()?.let {
                    _currentUserSubscription.value = parseUserSubscriptionSnapshot(uid, it)
                }
                moderationRef?.child(uid)?.get()?.await()?.let {
                    _currentUserModeration.value = parseUserModerationSnapshot(uid, it)
                }
                systemConfigRef?.get()?.await()?.let {
                    handleSystemConfigUpdated(parseSystemConfigSnapshot(it))
                }
            }
        }
    }

    fun consumeForcedDisconnectEvent() {
        _forcedDisconnectEvent.value = null
    }

    fun syncPlaySubscription(sub: UserSubscription) {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin) return
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            val existing = _currentUserSubscription.value
            if (existing.source == SubscriptionSource.ADMIN_GRANT || existing.status == SubscriptionStatus.REVOKED) {
                return@launch
            }
            val payload = mapOf(
                "uid" to uid,
                "plan" to sub.plan.name,
                "status" to sub.status.name,
                "source" to SubscriptionSource.PLAY_BILLING.name,
                "productId" to sub.productId.take(128),
                "expiresAt" to sub.expiresAt,
                "updatedAt" to System.currentTimeMillis(),
                "updatedBy" to uid,
                "note" to sub.note.take(240)
            )
            runCatching {
                subscriptionsRef?.child(uid)?.setValue(payload)?.await()
                logUserActivity("SUBSCRIPTION_SYNCED", "${sub.plan.name} (${sub.status.name})")
            }.onFailure { err ->
                Log.w(TAG, "Play subscription sync skipped: ${err.message}")
            }
        }
    }

    suspend fun submitAbuseReport(
        reportedUid: String,
        reportedName: String,
        reason: String,
        details: String = "",
        messageId: String = "",
        messagePreview: String = ""
    ): Result<String> {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin) {
            return Result.failure(IllegalStateException("Must be signed in as a user to submit a report."))
        }
        if (!ensureDatabaseInitialized()) {
            return Result.failure(IllegalStateException("Connection unavailable. Please try again."))
        }
        return runCatching {
            val ref = reportsRef?.push() ?: throw IllegalStateException("Reports service unavailable.")
            val reportId = ref.key ?: UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "id" to reportId.take(80),
                "reporterUid" to uid,
                "reporterName" to currentUserName.ifBlank { "ZeroTrace User" }.take(120),
                "reportedUid" to reportedUid.take(128),
                "reportedName" to reportedName.ifBlank { "ZeroTrace User" }.take(120),
                "reason" to reason.trim().ifBlank { "Other" }.take(80),
                "details" to details.trim().take(400),
                "messageId" to messageId.trim().take(128),
                "messagePreview" to messagePreview.trim().take(500),
                "status" to ReportStatus.OPEN.name,
                "adminNotes" to "",
                "createdAt" to now,
                "resolvedAt" to 0L,
                "resolvedBy" to ""
            )
            ref.setValue(payload).await()
            incrementUserStat("reportsSubmittedCount")
            logUserActivity("REPORT_SUBMITTED", "Reported ${reportedName.take(40)} ($reason)")
            reportId
        }
    }

    suspend fun adminGrantOrUpdateSubscription(
        targetUid: String,
        targetName: String,
        plan: SubscriptionPlan,
        status: SubscriptionStatus,
        durationDays: Int,
        note: String = ""
    ): Result<Unit> {
        if (!isCurrentUserSuperAdmin) return Result.failure(IllegalStateException("Unauthorized"))
        if (!ensureDatabaseInitialized()) return Result.failure(IllegalStateException("Firebase unavailable"))
        return runCatching {
            val now = System.currentTimeMillis()
            val expiresAt = when {
                plan == SubscriptionPlan.FREE || status != SubscriptionStatus.ACTIVE -> 0L
                durationDays <= 0 -> 0L
                else -> now + durationDays.toLong() * 86_400_000L
            }
            val productId = when (plan) {
                SubscriptionPlan.PRO_MONTHLY -> "zerotrace_pro_monthly"
                SubscriptionPlan.PRO_YEARLY -> "zerotrace_pro_yearly"
                SubscriptionPlan.FREE -> ""
            }
            val payload = mapOf(
                "uid" to targetUid,
                "plan" to plan.name,
                "status" to status.name,
                "source" to if (plan == SubscriptionPlan.FREE && status == SubscriptionStatus.ACTIVE) SubscriptionSource.NONE.name else SubscriptionSource.ADMIN_GRANT.name,
                "productId" to productId,
                "expiresAt" to expiresAt,
                "updatedAt" to now,
                "updatedBy" to currentUserId,
                "note" to note.trim().take(240)
            )
            subscriptionsRef?.child(targetUid)?.setValue(payload)?.await()
            logAdminAuditEvent(
                targetUid = targetUid,
                targetName = targetName,
                action = "ADMIN_SUBSCRIPTION",
                detail = "Set ${plan.label} (${status.label})" + if (note.isNotBlank()) " • ${note.take(80)}" else ""
            )
        }
    }

    suspend fun adminUpdateModeration(
        targetUid: String,
        targetName: String,
        isSuspended: Boolean,
        canSendMessages: Boolean,
        canMakeCalls: Boolean,
        canPostStatus: Boolean,
        reason: String
    ): Result<Unit> {
        if (!isCurrentUserSuperAdmin) return Result.failure(IllegalStateException("Unauthorized"))
        if (!ensureDatabaseInitialized()) return Result.failure(IllegalStateException("Firebase unavailable"))
        return runCatching {
            val existingForceTs = _adminModerationStates.value[targetUid]?.forceDisconnectAt ?: 0L
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "uid" to targetUid,
                "isSuspended" to isSuspended,
                "canSendMessages" to canSendMessages,
                "canMakeCalls" to canMakeCalls,
                "canPostStatus" to canPostStatus,
                "forceDisconnectAt" to existingForceTs,
                "reason" to reason.trim().take(300),
                "updatedAt" to now,
                "updatedBy" to currentUserId
            )
            moderationRef?.child(targetUid)?.setValue(payload)?.await()
            logAdminAuditEvent(
                targetUid = targetUid,
                targetName = targetName,
                action = "ADMIN_MODERATION",
                detail = "suspended=$isSuspended, msg=$canSendMessages, call=$canMakeCalls, status=$canPostStatus"
            )
        }
    }

    suspend fun adminForceDisconnectUser(
        targetUid: String,
        targetName: String,
        reason: String = "Session ended by Super Admin"
    ): Result<Unit> {
        if (!isCurrentUserSuperAdmin) return Result.failure(IllegalStateException("Unauthorized"))
        if (!ensureDatabaseInitialized()) return Result.failure(IllegalStateException("Firebase unavailable"))
        return runCatching {
            val existing = _adminModerationStates.value[targetUid] ?: UserModerationState(uid = targetUid)
            val now = System.currentTimeMillis()
            val payload = mapOf(
                "uid" to targetUid,
                "isSuspended" to existing.isSuspended,
                "canSendMessages" to existing.canSendMessages,
                "canMakeCalls" to existing.canMakeCalls,
                "canPostStatus" to existing.canPostStatus,
                "forceDisconnectAt" to now,
                "reason" to reason.trim().ifBlank { existing.reason }.take(300),
                "updatedAt" to now,
                "updatedBy" to currentUserId
            )
            moderationRef?.child(targetUid)?.setValue(payload)?.await()
            logAdminAuditEvent(
                targetUid = targetUid,
                targetName = targetName,
                action = "ADMIN_DISCONNECT",
                detail = "Forced session disconnect ($reason)"
            )
        }
    }

    suspend fun adminUpdateReportStatus(
        reportId: String,
        status: ReportStatus,
        adminNotes: String
    ): Result<Unit> {
        if (!isCurrentUserSuperAdmin) return Result.failure(IllegalStateException("Unauthorized"))
        if (!ensureDatabaseInitialized()) return Result.failure(IllegalStateException("Firebase unavailable"))
        return runCatching {
            val now = System.currentTimeMillis()
            val updates = mapOf(
                "status" to status.name,
                "adminNotes" to adminNotes.trim().take(400),
                "resolvedAt" to if (status == ReportStatus.RESOLVED || status == ReportStatus.DISMISSED) now else 0L,
                "resolvedBy" to currentUserId
            )
            reportsRef?.child(reportId)?.updateChildren(updates)?.await()
            logAdminAuditEvent(
                targetUid = currentUserId,
                targetName = currentUserName,
                action = "ADMIN_REPORT",
                detail = "Report $reportId -> ${status.name}"
            )
        }
    }

    suspend fun adminUpdateSystemConfig(config: SystemConfig): Result<Unit> {
        if (!isCurrentUserSuperAdmin) return Result.failure(IllegalStateException("Unauthorized"))
        if (!ensureDatabaseInitialized()) return Result.failure(IllegalStateException("Firebase unavailable"))
        return runCatching {
            val now = System.currentTimeMillis()
            val payload = linkedMapOf<String, Any>(
                "maintenanceMode" to config.maintenanceMode,
                "maintenanceMessage" to config.maintenanceMessage.trim().take(400),
                "announcementText" to config.announcementText.trim().take(400),
                "announcementLevel" to config.announcementLevel.name,
                "requireProForApp" to config.requireProForApp,
                "updatedAt" to now,
                "updatedBy" to currentUserId
            )
            config.toFeatureFlagsMap().forEach { (key, enabled) ->
                payload[key] = enabled
            }
            systemConfigRef?.setValue(payload)?.await()
            _systemConfig.value = config.copy(
                maintenanceMessage = config.maintenanceMessage.trim().take(400),
                announcementText = config.announcementText.trim().take(400),
                updatedAt = now,
                updatedBy = currentUserId
            )
            val disabledList = SystemFeature.entries.filter { !config.isFeatureToggleOn(it) }.map { it.key }
            logAdminAuditEvent(
                targetUid = currentUserId,
                targetName = currentUserName,
                action = "ADMIN_SYSTEM",
                detail = "maintenance=${config.maintenanceMode}, requirePro=${config.requireProForApp}, disabled=${if (disabledList.isEmpty()) "none" else disabledList.joinToString(",")}"
            )
        }
    }

    suspend fun adminFetchInviteTokensRaw(): List<Map<String, Any?>> {
        if (!isCurrentUserSuperAdmin) return emptyList()
        if (!ensureDatabaseInitialized()) return emptyList()
        return runCatching {
            val snap = database?.getReference("inviteTokens")?.get()?.await() ?: return@runCatching emptyList()
            if (!snap.exists()) return@runCatching emptyList()
            snap.children.mapNotNull { child ->
                val raw = child.value as? Map<*, *> ?: return@mapNotNull null
                val map = linkedMapOf<String, Any?>()
                raw.forEach { (k, v) ->
                    if (k != null) map[k.toString()] = v
                }
                if (!map.containsKey("tokenHash") && !child.key.isNullOrBlank()) {
                    map["tokenHash"] = child.key
                }
                map
            }
        }.getOrDefault(emptyList())
    }

    suspend fun adminRevokeInviteToken(
        tokenHash: String,
        reason: String = "Revoked by Super Admin"
    ): Result<Unit> {
        if (!isCurrentUserSuperAdmin) return Result.failure(IllegalStateException("Unauthorized"))
        if (!ensureDatabaseInitialized()) return Result.failure(IllegalStateException("Firebase unavailable"))
        val cleanHash = tokenHash.trim()
        if (cleanHash.isBlank()) return Result.failure(IllegalArgumentException("Missing tokenHash"))
        return runCatching {
            val db = database ?: throw IllegalStateException("Firebase unavailable")
            val tokenRef = db.getReference("inviteTokens").child(cleanHash)
            val snap = tokenRef.get().await()
            if (!snap.exists()) throw IllegalStateException("Invite token not found")

            val now = System.currentTimeMillis()
            val cleanReason = reason.trim().ifBlank { "Revoked by Super Admin" }.take(240)
            val updates = mapOf<String, Any>(
                "status" to "REVOKED",
                "revokedAt" to now,
                "revokedBy" to currentUserId,
                "revocationReason" to cleanReason
            )
            tokenRef.updateChildren(updates).await()

            val referralCodeHash = snap.child("referralCodeHash").getValue(String::class.java)
                ?.takeIf { it.isNotBlank() }
                ?: snap.child("codeHash").getValue(String::class.java).orEmpty()
            if (referralCodeHash.isNotBlank()) {
                runCatching {
                    db.getReference("referralCodes").child(referralCodeHash).updateChildren(updates).await()
                }
            }

            val inviterUid = snap.child("inviterUid").getValue(String::class.java).orEmpty()
            val inviteId = snap.child("inviteId").getValue(String::class.java).orEmpty()
            val inviterName = snap.child("inviterName").getValue(String::class.java).orEmpty()
            if (inviterUid.isNotBlank() && inviteId.isNotBlank()) {
                runCatching {
                    db.getReference("userInvites").child(inviterUid).child(inviteId).updateChildren(updates).await()
                }
            }

            logAdminAuditEvent(
                targetUid = inviterUid.ifBlank { currentUserId },
                targetName = inviterName.ifBlank { "Invite Token" },
                action = "ADMIN_REVOKE_INVITE",
                detail = "Revoked invite ${inviteId.ifBlank { cleanHash.take(12) }} ($cleanReason)"
            )
        }
    }

    private fun logAdminAuditEvent(
        targetUid: String,
        targetName: String,
        action: String,
        detail: String
    ) {
        scope.launch {
            runCatching {
                val ref = activityRef?.push() ?: return@runCatching
                val eventId = ref.key ?: UUID.randomUUID().toString()
                val payload = mapOf(
                    "id" to eventId.take(80),
                    "uid" to targetUid.take(128),
                    "userName" to targetName.ifBlank { "ZeroTrace User" }.take(120),
                    "userHandle" to "SuperAdmin -> ${targetUid.take(12)}",
                    "action" to action.take(40),
                    "detail" to detail.take(240),
                    "timestamp" to System.currentTimeMillis()
                )
                ref.setValue(payload).await()
            }
        }
    }

    private fun incrementUserStat(field: String) {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin) return
        scope.launch {
            runCatching {
                if (!ensureDatabaseInitialized()) return@runCatching
                val ref = userStatsRef?.child(uid) ?: return@runCatching
                ref.updateChildren(
                    mapOf(
                        field to ServerValue.increment(1),
                        "lastActiveAt" to System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private fun parseUserSubscriptionSnapshot(uid: String, snapshot: DataSnapshot): UserSubscription {
        if (!snapshot.exists()) return UserSubscription(uid = uid)
        val plan = runCatching {
            SubscriptionPlan.valueOf(snapshot.child("plan").getValue(String::class.java) ?: SubscriptionPlan.FREE.name)
        }.getOrDefault(SubscriptionPlan.FREE)
        val status = runCatching {
            SubscriptionStatus.valueOf(snapshot.child("status").getValue(String::class.java) ?: SubscriptionStatus.ACTIVE.name)
        }.getOrDefault(SubscriptionStatus.ACTIVE)
        val source = runCatching {
            SubscriptionSource.valueOf(snapshot.child("source").getValue(String::class.java) ?: SubscriptionSource.NONE.name)
        }.getOrDefault(SubscriptionSource.NONE)
        return UserSubscription(
            uid = uid,
            plan = plan,
            status = status,
            source = source,
            productId = snapshot.child("productId").getValue(String::class.java).orEmpty(),
            expiresAt = snapshot.child("expiresAt").getValue(Long::class.java) ?: 0L,
            updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L,
            updatedBy = snapshot.child("updatedBy").getValue(String::class.java).orEmpty(),
            note = snapshot.child("note").getValue(String::class.java).orEmpty()
        )
    }

    private fun parseUserModerationSnapshot(uid: String, snapshot: DataSnapshot): UserModerationState {
        if (!snapshot.exists()) return UserModerationState(uid = uid)
        return UserModerationState(
            uid = uid,
            isSuspended = snapshot.child("isSuspended").getValue(Boolean::class.java) ?: false,
            canSendMessages = snapshot.child("canSendMessages").getValue(Boolean::class.java) ?: true,
            canMakeCalls = snapshot.child("canMakeCalls").getValue(Boolean::class.java) ?: true,
            canPostStatus = snapshot.child("canPostStatus").getValue(Boolean::class.java) ?: true,
            forceDisconnectAt = snapshot.child("forceDisconnectAt").getValue(Long::class.java) ?: 0L,
            reason = snapshot.child("reason").getValue(String::class.java).orEmpty(),
            updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L,
            updatedBy = snapshot.child("updatedBy").getValue(String::class.java).orEmpty()
        )
    }

    private fun parseAdminReportsSnapshot(snapshot: DataSnapshot): List<AbuseReport> {
        val list = mutableListOf<AbuseReport>()
        for (child in snapshot.children) {
            val id = child.child("id").getValue(String::class.java) ?: child.key ?: continue
            val status = runCatching {
                ReportStatus.valueOf(child.child("status").getValue(String::class.java) ?: ReportStatus.OPEN.name)
            }.getOrDefault(ReportStatus.OPEN)
            list.add(
                AbuseReport(
                    id = id,
                    reporterUid = child.child("reporterUid").getValue(String::class.java).orEmpty(),
                    reporterName = child.child("reporterName").getValue(String::class.java).orEmpty().ifBlank { "ZeroTrace User" },
                    reportedUid = child.child("reportedUid").getValue(String::class.java).orEmpty(),
                    reportedName = child.child("reportedName").getValue(String::class.java).orEmpty().ifBlank { "ZeroTrace User" },
                    reason = child.child("reason").getValue(String::class.java).orEmpty(),
                    details = child.child("details").getValue(String::class.java).orEmpty(),
                    messageId = child.child("messageId").getValue(String::class.java).orEmpty(),
                    messagePreview = child.child("messagePreview").getValue(String::class.java).orEmpty(),
                    status = status,
                    adminNotes = child.child("adminNotes").getValue(String::class.java).orEmpty(),
                    createdAt = child.child("createdAt").getValue(Long::class.java) ?: 0L,
                    resolvedAt = child.child("resolvedAt").getValue(Long::class.java) ?: 0L,
                    resolvedBy = child.child("resolvedBy").getValue(String::class.java).orEmpty()
                )
            )
        }
        return list.sortedByDescending { it.createdAt }
    }

    private fun parseUserStatsSnapshot(snapshot: DataSnapshot): UserMetadataStats {
        return UserMetadataStats(
            messagesSentCount = snapshot.child("messagesSentCount").getValue(Long::class.java) ?: 0L,
            callsStartedCount = snapshot.child("callsStartedCount").getValue(Long::class.java) ?: 0L,
            statusesPostedCount = snapshot.child("statusesPostedCount").getValue(Long::class.java) ?: 0L,
            reportsSubmittedCount = snapshot.child("reportsSubmittedCount").getValue(Long::class.java) ?: 0L,
            lastActiveAt = snapshot.child("lastActiveAt").getValue(Long::class.java) ?: 0L
        )
    }

    private fun parseSystemConfigSnapshot(snapshot: DataSnapshot): SystemConfig {
        if (!snapshot.exists()) return SystemConfig()
        val level = runCatching {
            AnnouncementLevel.valueOf(snapshot.child("announcementLevel").getValue(String::class.java) ?: AnnouncementLevel.INFO.name)
        }.getOrDefault(AnnouncementLevel.INFO)
        return SystemConfig(
            maintenanceMode = snapshot.child("maintenanceMode").getValue(Boolean::class.java) ?: false,
            maintenanceMessage = snapshot.child("maintenanceMessage").getValue(String::class.java)
                ?.takeIf { it.isNotBlank() }
                ?: "ZeroTrace is undergoing scheduled maintenance. Please check back shortly.",
            announcementText = snapshot.child("announcementText").getValue(String::class.java).orEmpty(),
            announcementLevel = level,
            requireProForApp = snapshot.child("requireProForApp").getValue(Boolean::class.java) ?: false,
            subscriptionsMenuEnabled = snapshot.child("subscriptionsMenuEnabled").getValue(Boolean::class.java) ?: true,
            messagingEnabled = snapshot.child("messagingEnabled").getValue(Boolean::class.java) ?: true,
            mediaSharingEnabled = snapshot.child("mediaSharingEnabled").getValue(Boolean::class.java) ?: true,
            voiceMessagesEnabled = snapshot.child("voiceMessagesEnabled").getValue(Boolean::class.java) ?: true,
            callsEnabled = snapshot.child("callsEnabled").getValue(Boolean::class.java) ?: true,
            videoCallsEnabled = snapshot.child("videoCallsEnabled").getValue(Boolean::class.java) ?: true,
            statusStoriesEnabled = snapshot.child("statusStoriesEnabled").getValue(Boolean::class.java) ?: true,
            vaultEnabled = snapshot.child("vaultEnabled").getValue(Boolean::class.java) ?: true,
            smartRepliesEnabled = snapshot.child("smartRepliesEnabled").getValue(Boolean::class.java) ?: true,
            liveTypingEnabled = snapshot.child("liveTypingEnabled").getValue(Boolean::class.java) ?: true,
            messageEditingEnabled = snapshot.child("messageEditingEnabled").getValue(Boolean::class.java) ?: true,
            reactionsEnabled = snapshot.child("reactionsEnabled").getValue(Boolean::class.java) ?: true,
            messageForwardingEnabled = snapshot.child("messageForwardingEnabled").getValue(Boolean::class.java) ?: true,
            disappearingMessagesEnabled = snapshot.child("disappearingMessagesEnabled").getValue(Boolean::class.java) ?: true,
            invitesEnabled = snapshot.child("invitesEnabled").getValue(Boolean::class.java) ?: true,
            peopleSearchEnabled = snapshot.child("peopleSearchEnabled").getValue(Boolean::class.java) ?: true,
            businessFeaturesEnabled = snapshot.child("businessFeaturesEnabled").getValue(Boolean::class.java) ?: true,
            updatedAt = snapshot.child("updatedAt").getValue(Long::class.java) ?: 0L,
            updatedBy = snapshot.child("updatedBy").getValue(String::class.java).orEmpty()
        )
    }

    private fun rebuildAdminUsersList() {
        val usersSnap = cachedUsersSnapshot ?: return
        val presenceSnap = cachedPresenceSnapshot
        val list = mutableListOf<AdminRegisteredUser>()
        for (child in usersSnap.children) {
            val uid = child.child("uid").getValue(String::class.java) ?: child.key ?: continue
            val pChild = presenceSnap?.child(uid)
            val isOnline = pChild?.child("online")?.getValue(Boolean::class.java) ?: false
            val lastSeen = pChild?.child("lastSeen")?.getValue(Long::class.java) ?: 0L
            list.add(
                AdminRegisteredUser(
                    uid = uid,
                    name = child.child("name").getValue(String::class.java).orEmpty().ifBlank { "ZeroTrace User" },
                    email = child.child("email").getValue(String::class.java).orEmpty(),
                    phoneNumber = child.child("phoneNumber").getValue(String::class.java).orEmpty(),
                    connectId = child.child("connectId").getValue(String::class.java)
                        ?: child.child("phoneOrHandle").getValue(String::class.java).orEmpty(),
                    statusMessage = child.child("statusMessage").getValue(String::class.java).orEmpty(),
                    avatarSeed = child.child("avatarSeed").getValue(String::class.java).orEmpty().ifBlank { uid },
                    isOnline = isOnline,
                    lastSeen = lastSeen
                )
            )
        }
        _adminUsers.value = list.sortedWith(
            compareByDescending<AdminRegisteredUser> { it.isOnline }
                .thenByDescending { it.lastSeen }
                .thenBy { it.name.lowercase() }
        )
    }

    private fun parseAdminActivitySnapshot(snapshot: DataSnapshot): List<AdminActivityEvent> {
        val events = mutableListOf<AdminActivityEvent>()
        for (child in snapshot.children) {
            val id = child.child("id").getValue(String::class.java) ?: child.key ?: continue
            val uid = child.child("uid").getValue(String::class.java) ?: continue
            val action = child.child("action").getValue(String::class.java) ?: "EVENT"
            val timestamp = child.child("timestamp").getValue(Long::class.java) ?: 0L
            events.add(
                AdminActivityEvent(
                    id = id,
                    uid = uid,
                    userName = child.child("userName").getValue(String::class.java).orEmpty().ifBlank { "ZeroTrace User" },
                    userHandle = child.child("userHandle").getValue(String::class.java).orEmpty(),
                    action = action,
                    detail = child.child("detail").getValue(String::class.java).orEmpty(),
                    timestamp = timestamp
                )
            )
        }
        return events.sortedByDescending { it.timestamp }
    }

    fun logUserActivity(action: String, detail: String = "") {
        if (currentUserId.isBlank() || isCurrentUserSuperAdmin) return
        when (action) {
            "MESSAGE_SENT" -> incrementUserStat("messagesSentCount")
            "CALL_STARTED" -> incrementUserStat("callsStartedCount")
            "STATUS_POSTED" -> incrementUserStat("statusesPostedCount")
        }
        scope.launch {
            try {
                if (!ensureDatabaseInitialized()) return@launch
                val ref = activityRef?.push() ?: return@launch
                val eventId = ref.key ?: UUID.randomUUID().toString()
                val handle = currentUserEmail.ifBlank { currentUserPhone }
                    .ifBlank { currentUserHandle }
                    .ifBlank { currentUserId }
                val payload = mapOf(
                    "id" to eventId.take(80),
                    "uid" to currentUserId,
                    "userName" to currentUserName.ifBlank { "ZeroTrace User" }.take(120),
                    "userHandle" to handle.take(160),
                    "action" to action.take(40),
                    "detail" to detail.take(240),
                    "timestamp" to System.currentTimeMillis()
                )
                ref.setValue(payload)
            } catch (e: Exception) {
                Log.w(TAG, "Activity log skipped: ${e.message}")
            }
        }
    }

    private fun currentDiscoverabilitySettings(uid: String): DiscoverabilitySettings {
        return if (ConnectApp.isInitialized) {
            ConnectApp.instance.chatPreferences.getDiscoverability(uid)
        } else {
            DiscoverabilitySettings()
        }
    }

    private fun discoverabilityToMap(settings: DiscoverabilitySettings): Map<String, Any> = mapOf(
        "visibility" to settings.visibility.name,
        "searchableByUsername" to settings.searchableByUsername,
        "searchableByEmail" to settings.searchableByEmail,
        "searchableByPhone" to settings.searchableByPhone,
        "contactDiscoveryEnabled" to settings.contactDiscoveryEnabled,
        "updatedAt" to System.currentTimeMillis()
    )

    private suspend fun pullRemoteDiscoverabilityIfPresent(uid: String) {
        runCatching {
            val snap = usersRef?.child(uid)?.child("discoverability")?.get()?.await() ?: return
            if (!snap.exists()) return
            val visRaw = snap.child("visibility").getValue(String::class.java)
                ?: DiscoverabilityVisibility.NOBODY.name
            val visibility = runCatching { DiscoverabilityVisibility.valueOf(visRaw) }
                .getOrDefault(DiscoverabilityVisibility.NOBODY)
            val remote = DiscoverabilitySettings(
                visibility = visibility,
                searchableByUsername = snap.child("searchableByUsername").getValue(Boolean::class.java) ?: false,
                searchableByEmail = snap.child("searchableByEmail").getValue(Boolean::class.java) ?: false,
                searchableByPhone = snap.child("searchableByPhone").getValue(Boolean::class.java) ?: false,
                contactDiscoveryEnabled = snap.child("contactDiscoveryEnabled").getValue(Boolean::class.java) ?: false
            )
            if (ConnectApp.isInitialized) {
                ConnectApp.instance.authManager.applyRemoteDiscoverability(uid, remote)
            }
            syncDiscoveryIndexEntries(
                uid = uid,
                name = currentUserName,
                phoneOrHandle = currentUserHandle,
                email = currentUserEmail,
                phoneNumber = currentUserPhone,
                avatarSeed = currentUserAvatarSeed.ifBlank { uid },
                settings = remote
            )
            _searchRevision.value++
        }
    }

    fun syncDiscoverabilitySettings(settings: DiscoverabilitySettings) {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin) return
        _searchRevision.value++
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            runCatching {
                usersRef?.child(uid)?.child("discoverability")?.setValue(discoverabilityToMap(settings))?.await()
                syncDiscoveryIndexEntries(
                    uid = uid,
                    name = currentUserName,
                    phoneOrHandle = currentUserHandle,
                    email = currentUserEmail,
                    phoneNumber = currentUserPhone,
                    avatarSeed = currentUserAvatarSeed.ifBlank { uid },
                    settings = settings
                )
                logUserActivity("PRIVACY_UPDATED", "Updated discoverability to ${settings.visibility.name}")
            }.onFailure { err ->
                Log.w(TAG, "Failed to sync discoverability: ${err.message}")
            }
        }
    }

    private suspend fun pullRemoteAvatarVisibilityIfPresent(uid: String) {
        runCatching {
            val snap = avatarsRef?.child(uid)?.child("visibility")?.get()?.await() ?: return
            if (!snap.exists()) return
            val visRaw = snap.getValue(String::class.java) ?: return
            val remoteVis = runCatching { ProfilePhotoVisibility.valueOf(visRaw) }.getOrNull() ?: return
            if (ConnectApp.isInitialized) {
                ConnectApp.instance.authManager.applyRemoteProfilePhotoVisibility(uid, remoteVis)
            }
        }
    }

    fun syncProfileAvatar(
        photoPath: String?,
        visibility: ProfilePhotoVisibility,
        clearPhotoIfNull: Boolean = false
    ) {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin) return
        _searchRevision.value++
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            val ref = avatarsRef?.child(uid) ?: return@launch
            runCatching {
                val now = System.currentTimeMillis()
                when {
                    visibility == ProfilePhotoVisibility.NOBODY || (photoPath.isNullOrBlank() && clearPhotoIfNull) -> {
                        ref.setValue(
                            mapOf(
                                "visibility" to visibility.name,
                                "updatedAt" to now
                            )
                        ).await()
                    }
                    !photoPath.isNullOrBlank() -> {
                        val encoded = LocalMediaManager.encodeProfileAvatarForRelay(photoPath)
                        if (!encoded.isNullOrBlank()) {
                            ref.setValue(
                                mapOf(
                                    "visibility" to visibility.name,
                                    "photoBase64" to encoded,
                                    "updatedAt" to now
                                )
                            ).await()
                        } else {
                            ref.child("visibility").setValue(visibility.name).await()
                            ref.child("updatedAt").setValue(now).await()
                        }
                    }
                    else -> {
                        ref.child("visibility").setValue(visibility.name).await()
                        ref.child("updatedAt").setValue(now).await()
                    }
                }
                logUserActivity("AVATAR_VISIBILITY", "Profile photo visibility: ${visibility.name}")
            }.onFailure { err ->
                Log.w(TAG, "Failed to sync profile avatar: ${err.message}")
            }
        }
    }

    private fun contactToSavedPayload(contact: Contact): Map<String, Any> = mapOf(
        "id" to contact.id,
        "name" to PublicIdentityUtils.resolvePublicDisplayName(contact.name, internalUid = contact.id).take(120),
        "phoneOrHandle" to PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = contact.phoneOrHandle,
            email = contact.email,
            phoneNumber = contact.phoneNumber,
            internalUid = contact.id
        ).take(160),
        "avatarSeed" to PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed).take(128),
        "statusMessage" to contact.statusMessage.trim().take(200),
        "isFavorite" to contact.isFavorite,
        "savedAt" to System.currentTimeMillis()
    )

    fun syncContactRelationship(peerId: String, approved: Boolean, contact: Contact? = null) {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin || peerId.isBlank() || peerId == uid || isDemoContact(peerId)) return
        if (!approved) {
            _searchRevision.value++
        }
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            val cRef = contactsRef?.child(uid)?.child(peerId)
            val sRef = savedContactsRef?.child(uid)?.child(peerId)
            runCatching {
                if (approved) {
                    cRef?.setValue(true)?.await()
                    val resolved = contact ?: repository.getContact(peerId)
                    if (resolved != null) {
                        sRef?.setValue(contactToSavedPayload(resolved))?.await()
                    }
                } else {
                    cRef?.removeValue()?.await()
                    sRef?.removeValue()?.await()
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to sync contact relationship ($peerId): ${err.message}")
            }
        }
    }

    fun syncContactBlock(targetId: String, blocked: Boolean) {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin || targetId.isBlank() || targetId == uid || isDemoContact(targetId)) return
        _searchRevision.value++
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            val ref = blocksRef?.child(uid)?.child(targetId) ?: return@launch
            runCatching {
                if (blocked) ref.setValue(true).await() else ref.removeValue().await()
            }.onFailure { err ->
                Log.w(TAG, "Failed to sync block state ($targetId): ${err.message}")
            }
        }
    }

    private suspend fun pullAndSyncContactsAndBlocks(uid: String) {
        if (uid.isBlank() || isCurrentUserSuperAdmin) return
        runCatching {
            val remoteBlocksSnap = runCatching { blocksRef?.child(uid)?.get()?.await() }.getOrNull()
            val remoteBlockedIds = mutableSetOf<String>()
            if (remoteBlocksSnap != null && remoteBlocksSnap.exists()) {
                for (child in remoteBlocksSnap.children) {
                    val peerId = child.key.orEmpty()
                    val isBlocked = child.getValue(Boolean::class.java) == true
                    if (peerId.isNotBlank() && peerId != uid && !isDemoContact(peerId) && isBlocked) {
                        remoteBlockedIds += peerId
                    }
                }
            }

            val remoteSavedMap = LinkedHashMap<String, Contact>()
            val savedSnap = runCatching { savedContactsRef?.child(uid)?.get()?.await() }.getOrNull()
            if (savedSnap != null && savedSnap.exists()) {
                for (child in savedSnap.children) {
                    val peerId = child.child("id").getValue(String::class.java)?.trim().orEmpty()
                        .ifBlank { child.key.orEmpty() }
                    if (peerId.isBlank() || peerId == uid || isDemoContact(peerId) || peerId in remoteBlockedIds) continue
                    val rawName = child.child("name").getValue(String::class.java)?.trim()
                    val name = PublicIdentityUtils.resolvePublicDisplayName(rawName, internalUid = peerId)
                    val rawHandle = child.child("phoneOrHandle").getValue(String::class.java)?.trim()
                    val handle = PublicIdentityUtils.resolvePublicHandle(rawHandle, internalUid = peerId)
                    val rawSeed = child.child("avatarSeed").getValue(String::class.java)?.trim()
                    val seed = PublicIdentityUtils.opaqueAvatarSeed(peerId, rawSeed)
                    val statusMsg = child.child("statusMessage").getValue(String::class.java)?.trim()
                        ?.ifBlank { "Saved ZeroTrace Contact" } ?: "Saved ZeroTrace Contact"
                    val isFavorite = child.child("isFavorite").getValue(Boolean::class.java) == true
                    val savedAt = child.child("savedAt").getValue(Long::class.java) ?: System.currentTimeMillis()
                    remoteSavedMap[peerId] = Contact(
                        id = peerId,
                        name = name,
                        phoneOrHandle = handle,
                        statusMessage = statusMsg,
                        avatarSeed = seed,
                        lastSeen = savedAt,
                        isOnline = false,
                        isSaved = true,
                        isBlocked = false,
                        isFavorite = isFavorite
                    )
                }
            }

            val contactsSnap = runCatching { contactsRef?.child(uid)?.get()?.await() }.getOrNull()
            if (contactsSnap != null && contactsSnap.exists()) {
                for (child in contactsSnap.children) {
                    val peerId = child.key.orEmpty()
                    val approved = child.getValue(Boolean::class.java) == true
                    if (!approved || peerId.isBlank() || peerId == uid || isDemoContact(peerId) || peerId in remoteBlockedIds) continue
                    if (peerId !in remoteSavedMap && repository.getContact(peerId)?.isSaved != true) {
                        val statusSnap = runCatching { discoveryStatusRef?.child(peerId)?.get()?.await() }.getOrNull()
                        val dName = PublicIdentityUtils.resolvePublicDisplayName(
                            statusSnap?.child("displayName")?.getValue(String::class.java),
                            internalUid = peerId
                        )
                        val uName = statusSnap?.child("username")?.getValue(String::class.java)?.trim()
                            ?.removePrefix("@").orEmpty()
                        val dSeed = PublicIdentityUtils.opaqueAvatarSeed(
                            peerId,
                            statusSnap?.child("avatarSeed")?.getValue(String::class.java)
                        )
                        val dHandle = PublicIdentityUtils.resolvePublicHandle(
                            phoneOrHandle = if (uName.isNotBlank()) "@$uName" else "",
                            username = uName,
                            internalUid = peerId
                        )
                        remoteSavedMap[peerId] = Contact(
                            id = peerId,
                            name = dName,
                            phoneOrHandle = dHandle,
                            statusMessage = "Saved ZeroTrace Contact",
                            avatarSeed = dSeed,
                            isOnline = false,
                            isSaved = true,
                            isBlocked = false
                        )
                    }
                }
            }

            if (remoteSavedMap.isNotEmpty() || remoteBlockedIds.isNotEmpty()) {
                repository.mergeRemoteSavedContacts(remoteSavedMap.values.toList(), remoteBlockedIds)
            }

            val saved = repository.getSavedContacts()
                .filter { it.id != uid && !isDemoContact(it.id) && !it.isBlocked }
            if (saved.isNotEmpty()) {
                val contactsUpdates = saved.associate { it.id to true }
                contactsRef?.child(uid)?.updateChildren(contactsUpdates)?.await()
                val savedPayloadUpdates = saved.associate { it.id to contactToSavedPayload(it) }
                savedContactsRef?.child(uid)?.updateChildren(savedPayloadUpdates)?.await()
            }

            val blockedIds = repository.getBlockedContactIds()
                .filter { it != uid && !isDemoContact(it) }
            if (blockedIds.isNotEmpty()) {
                val blocksUpdates = blockedIds.associateWith { true }
                blocksRef?.child(uid)?.updateChildren(blocksUpdates)?.await()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed contacts/blocks pull-and-sync: ${err.message}")
        }
    }

    private fun publishUserDirectoryEntry(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String,
        phoneNumber: String,
        statusMessage: String,
        avatarSeed: String
    ) {
        try {
            val cleanName = PublicIdentityUtils.resolvePublicDisplayName(name, internalUid = uid)
            val cleanEmail = email.trim().lowercase()
            val cleanPhone = phoneNumber.trim().replace(" ", "").replace("-", "")
            val digits = cleanPhone.filter { it.isDigit() }
            val last10 = if (digits.length >= 10) digits.takeLast(10) else digits
            val connectId = PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = cleanEmail.ifBlank { cleanPhone }.ifBlank { phoneOrHandle },
                email = cleanEmail,
                phoneNumber = cleanPhone,
                internalUid = uid
            )
            val safeAvatarSeed = PublicIdentityUtils.opaqueAvatarSeed(uid, avatarSeed).take(128)
            val usernameRaw = cleanName.trim().removePrefix("@")
            val disc = currentDiscoverabilitySettings(uid)

            val profileMap = mapOf(
                "uid" to uid,
                "name" to cleanName,
                "nameLower" to cleanName.lowercase(),
                "username" to usernameRaw,
                "usernameLower" to usernameRaw.lowercase(),
                "phoneOrHandle" to connectId,
                "connectId" to connectId,
                "email" to cleanEmail,
                "phoneNumber" to cleanPhone,
                "phoneDigits" to digits,
                "phoneLast10" to last10,
                "statusMessage" to statusMessage.take(200),
                "avatarSeed" to safeAvatarSeed,
                "discoverability" to discoverabilityToMap(disc)
            )
            usersRef?.child(uid)?.setValue(profileMap)
            scope.launch {
                syncDiscoveryIndexEntries(
                    uid = uid,
                    name = cleanName,
                    phoneOrHandle = connectId,
                    email = cleanEmail,
                    phoneNumber = cleanPhone,
                    avatarSeed = safeAvatarSeed,
                    settings = disc
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Directory publish error: ${e.message}")
        }
    }

    private fun hashDiscoveryToken(prefix: String, normalizedValue: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$prefix:$normalizedValue".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun isValidEmailForDiscovery(value: String): Boolean {
        val clean = value.trim().lowercase()
        if (clean.length < 5 || clean.length > 160) return false
        val atIdx = clean.indexOf('@')
        if (atIdx <= 0) return false
        val local = clean.substring(0, atIdx)
        val domain = clean.substring(atIdx + 1)
        if (local.isBlank() || domain.isBlank() || domain.startsWith('.') || domain.endsWith('.')) return false
        return domain.contains('.') && !clean.any { it.isWhitespace() }
    }

    private suspend fun syncDiscoveryIndexEntries(
        uid: String,
        name: String,
        phoneOrHandle: String,
        email: String,
        phoneNumber: String,
        avatarSeed: String,
        settings: DiscoverabilitySettings
    ) {
        if (!ensureDatabaseInitialized()) return
        val cleanName = name.trim().ifBlank { "ZeroTrace User" }.take(120)
        val usernameRaw = cleanName.removePrefix("@").trim().take(64)
        val usernameLower = usernameRaw.lowercase()
        val cleanEmail = email.trim().lowercase()
        val cleanPhone = phoneNumber.trim().replace(" ", "").replace("-", "")
        val digits = cleanPhone.filter { it.isDigit() }
        val last10 = if (digits.length >= 10) digits.takeLast(10) else digits
        val cleanAvatarSeed = PublicIdentityUtils.opaqueAvatarSeed(uid, avatarSeed).take(128)

        runCatching {
            discoveryStatusRef?.child(uid)?.setValue(
                mapOf(
                    "uid" to uid,
                    "displayName" to cleanName,
                    "username" to usernameRaw,
                    "avatarSeed" to cleanAvatarSeed,
                    "visibility" to settings.visibility.name,
                    "searchableByUsername" to settings.searchableByUsername,
                    "searchableByEmail" to settings.searchableByEmail,
                    "searchableByPhone" to settings.searchableByPhone,
                    "contactDiscoveryEnabled" to settings.contactDiscoveryEnabled
                )
            )?.await()
        }.onFailure { err ->
            Log.w(TAG, "Failed to sync discoveryStatus: ${err.message}")
        }

        val desiredTokens = linkedSetOf<String>()
        if (settings.visibility != DiscoverabilityVisibility.NOBODY) {
            if (settings.searchableByUsername && usernameLower.length >= 3) {
                desiredTokens += hashDiscoveryToken("username", usernameLower)
                val handleClean = phoneOrHandle.trim().removePrefix("@").lowercase()
                if (handleClean.length >= 3 && !handleClean.contains("@")) {
                    desiredTokens += hashDiscoveryToken("username", handleClean)
                }
            }
            if (settings.searchableByEmail && isValidEmailForDiscovery(cleanEmail)) {
                desiredTokens += hashDiscoveryToken("email", cleanEmail)
            }
            if (settings.searchableByPhone && digits.length >= 7) {
                desiredTokens += hashDiscoveryToken("phone", last10)
                if (digits.length < 10) {
                    desiredTokens += hashDiscoveryToken("phone_short", digits)
                }
            }
            if (settings.contactDiscoveryEnabled) {
                if (isValidEmailForDiscovery(cleanEmail)) {
                    desiredTokens += hashDiscoveryToken("contact_email", cleanEmail)
                }
                if (digits.length >= 7) {
                    desiredTokens += hashDiscoveryToken("contact_phone", last10)
                    if (digits.length < 10) {
                        desiredTokens += hashDiscoveryToken("contact_phone_short", digits)
                    }
                }
            }
        }

        val prefsKey = "discovery_tokens_$uid"
        val previousTokens = controlPrefs.getStringSet(prefsKey, emptySet()).orEmpty()
        val staleTokens = previousTokens - desiredTokens
        for (stale in staleTokens) {
            runCatching { discoveryIndexRef?.child(stale)?.removeValue()?.await() }
        }

        if (settings.visibility != DiscoverabilityVisibility.NOBODY && desiredTokens.isNotEmpty()) {
            val payload = mapOf(
                "uid" to uid,
                "displayName" to cleanName,
                "username" to usernameRaw,
                "avatarSeed" to cleanAvatarSeed,
                "visibility" to settings.visibility.name
            )
            for (token in desiredTokens) {
                runCatching { discoveryIndexRef?.child(token)?.setValue(payload)?.await() }
                    .onFailure { err ->
                        Log.w(TAG, "Discovery token write skipped ($token): ${err.message}")
                    }
            }
        }
        controlPrefs.edit().putStringSet(prefsKey, desiredTokens.toSet()).apply()
    }

    private class BackendEndpointUnavailableException(message: String) : IllegalStateException(message)

    private suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): String {
        val user = FirebaseAuth.getInstance().currentUser
            ?: throw IllegalStateException("Authentication required to search users.")
        return user.getIdToken(forceRefresh).await().token
            ?: throw IllegalStateException("Unable to obtain authentication token.")
    }

    private suspend fun postJsonToBackend(endpoint: String, payload: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            fun executeCall(token: String): Pair<Int, String> {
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
                    setRequestProperty("Pragma", "no-cache")
                }
                try {
                    OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(payload.toString())
                        writer.flush()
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

            var token = getFirebaseIdToken(forceRefresh = false)
            var (code, body) = executeCall(token)
            if (code == 401) {
                token = getFirebaseIdToken(forceRefresh = true)
                val retry = executeCall(token)
                code = retry.first
                body = retry.second
            }

            if (code !in 200..299) {
                val serverErr = runCatching { JSONObject(body).optString("error") }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                val message = when (code) {
                    401 -> serverErr ?: "Unauthorized search request."
                    429 -> serverErr ?: "Too many discovery requests. Please wait a moment."
                    400 -> serverErr ?: "Invalid discovery query."
                    404 -> throw BackendEndpointUnavailableException(
                        serverErr ?: "Discovery backend unavailable (HTTP 404)."
                    )
                    else -> serverErr ?: "Discovery backend unavailable (HTTP $code)."
                }
                throw IllegalStateException(message)
            }

            if (body.isBlank()) JSONObject() else JSONObject(body)
        }

    private suspend fun fetchVisibleAvatarForDiscovery(uid: String): String? {
        return runCatching {
            val snap = avatarsRef?.child(uid)?.get()?.await() ?: return null
            if (!snap.exists()) return null
            val base64 = snap.child("photoBase64").getValue(String::class.java)?.trim().orEmpty()
            if (base64.isBlank()) {
                if (repository.getContact(uid)?.isSaved != true) {
                    LocalMediaManager.deletePeerAvatar(context, uid)
                    _contactAvatarPhotos.value -= uid
                }
                null
            } else {
                val savedPath = LocalMediaManager.savePeerAvatarFromBase64(context, uid, base64)
                if (savedPath != null) {
                    _contactAvatarPhotos.value += (uid to savedPath)
                }
                savedPath
            }
        }.getOrNull()
    }

    private suspend fun lookupDiscoveryTokenViaRtdb(
        tokenHash: String,
        matchedBy: String,
        blockedIds: Set<String>
    ): Contact? {
        if (!ensureDatabaseInitialized()) return null
        val snap = runCatching { discoveryIndexRef?.child(tokenHash)?.get()?.await() }.getOrNull()
            ?: return null
        if (!snap.exists()) return null
        val uid = snap.child("uid").getValue(String::class.java)?.trim().orEmpty()
        if (uid.isBlank() || uid == currentUserId || uid in blockedIds) return null

        val displayName = PublicIdentityUtils.resolvePublicDisplayName(
            snap.child("displayName").getValue(String::class.java),
            internalUid = uid
        )
        val username = snap.child("username").getValue(String::class.java)?.trim()
            ?.removePrefix("@").orEmpty()
        val avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(
            uid,
            snap.child("avatarSeed").getValue(String::class.java)
        )

        fetchVisibleAvatarForDiscovery(uid)

        val matchHint = when (matchedBy) {
            "USERNAME" -> "Matched by username"
            "EMAIL" -> "Matched by email"
            "PHONE" -> "Matched by phone"
            "CONTACT_DISCOVERY" -> "Matched via contacts"
            else -> "Discoverable user"
        }
        val safeHandle = PublicIdentityUtils.resolvePublicHandle(
            phoneOrHandle = if (username.isNotBlank()) "@$username" else "",
            username = username,
            internalUid = uid
        )

        return Contact(
            id = uid,
            name = displayName,
            phoneOrHandle = safeHandle,
            email = "",
            phoneNumber = "",
            statusMessage = matchHint,
            avatarSeed = avatarSeed,
            isOnline = false,
            isSaved = false,
            isBlocked = false
        )
    }

    private suspend fun searchUsersViaRtdbIndex(
        rawQuery: String,
        channel: DiscoverySearchChannel
    ): List<Contact> {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return emptyList()
        val digits = trimmed.filter { it.isDigit() }
        val hasOnlyPhoneChars = trimmed.all { it.isDigit() || it in setOf('+', '-', ' ', '(', ')') }
        val looksLikePhone = digits.length >= 7 && hasOnlyPhoneChars
        val looksLikeEmail = trimmed.contains("@") && !trimmed.startsWith("@")

        val resolvedChannel = when (channel) {
            DiscoverySearchChannel.EMAIL -> {
                if (!isValidEmailForDiscovery(trimmed)) throw IllegalArgumentException("Enter a complete email address.")
                DiscoverySearchChannel.EMAIL
            }
            DiscoverySearchChannel.PHONE -> {
                if (!looksLikePhone) throw IllegalArgumentException("Enter at least 7 phone digits.")
                DiscoverySearchChannel.PHONE
            }
            DiscoverySearchChannel.USERNAME -> {
                val uname = trimmed.removePrefix("@").trim().lowercase()
                if (uname.length < 3 || uname.contains("@")) {
                    throw IllegalArgumentException("Username must be at least 3 characters.")
                }
                DiscoverySearchChannel.USERNAME
            }
            DiscoverySearchChannel.CONTACT_DISCOVERY, DiscoverySearchChannel.AUTO -> when {
                looksLikeEmail -> {
                    if (!isValidEmailForDiscovery(trimmed)) throw IllegalArgumentException("Enter a complete email address.")
                    DiscoverySearchChannel.EMAIL
                }
                looksLikePhone -> DiscoverySearchChannel.PHONE
                hasOnlyPhoneChars && digits.isNotEmpty() ->
                    throw IllegalArgumentException("Enter at least 7 phone digits.")
                else -> {
                    val uname = trimmed.removePrefix("@").trim().lowercase()
                    if (uname.length < 3) {
                        throw IllegalArgumentException("Enter at least 3 characters, a valid email, or 7+ phone digits.")
                    }
                    DiscoverySearchChannel.USERNAME
                }
            }
        }

        val tokensToQuery = when (resolvedChannel) {
            DiscoverySearchChannel.EMAIL -> listOf(hashDiscoveryToken("email", trimmed.lowercase()))
            DiscoverySearchChannel.PHONE -> buildList {
                val last10 = if (digits.length >= 10) digits.takeLast(10) else digits
                add(hashDiscoveryToken("phone", last10))
                if (digits.length < 10) add(hashDiscoveryToken("phone_short", digits))
            }
            DiscoverySearchChannel.USERNAME -> listOf(
                hashDiscoveryToken("username", trimmed.removePrefix("@").trim().lowercase())
            )
            else -> emptyList()
        }

        val blockedIds = repository.getBlockedContactIds()
        val matches = LinkedHashMap<String, Contact>()
        for (token in tokensToQuery) {
            val hit = lookupDiscoveryTokenViaRtdb(token, resolvedChannel.name, blockedIds)
            if (hit != null) matches[hit.id] = hit
        }
        return matches.values.toList()
    }

    private suspend fun discoverContactsViaRtdbIndex(
        identifiers: List<Pair<String, String>>,
        blockedIds: Set<String>
    ): List<Contact> = coroutineScope {
        val uniqueTokens = linkedSetOf<String>()
        for ((type, rawValue) in identifiers) {
            val cleanVal = rawValue.trim()
            if (cleanVal.isBlank()) continue
            when (type.trim().uppercase()) {
                "EMAIL" -> if (isValidEmailForDiscovery(cleanVal)) {
                    uniqueTokens += hashDiscoveryToken("contact_email", cleanVal.lowercase())
                }
                "PHONE" -> {
                    val digits = cleanVal.filter { it.isDigit() }
                    if (digits.length >= 7) {
                        val last10 = if (digits.length >= 10) digits.takeLast(10) else digits
                        uniqueTokens += hashDiscoveryToken("contact_phone", last10)
                        if (digits.length < 10) {
                            uniqueTokens += hashDiscoveryToken("contact_phone_short", digits)
                        }
                    }
                }
            }
            if (uniqueTokens.size >= 600) break
        }

        val combined = LinkedHashMap<String, Contact>()
        uniqueTokens.chunked(40).forEach { batch ->
            val hits = batch.map { token ->
                async { lookupDiscoveryTokenViaRtdb(token, "CONTACT_DISCOVERY", blockedIds) }
            }.awaitAll()
            hits.filterNotNull().forEach { contact ->
                combined[contact.id] = contact
            }
        }
        combined.values.toList()
    }

    private suspend fun verifyTargetDiscoverableViaRtdb(
        targetUid: String,
        channel: DiscoverySearchChannel
    ): Boolean {
        if (!ensureDatabaseInitialized()) return false
        val snap = runCatching { discoveryStatusRef?.child(targetUid)?.get()?.await() }.getOrNull()
            ?: return false
        if (!snap.exists()) return false
        val visibility = snap.child("visibility").getValue(String::class.java).orEmpty()
        if (visibility == DiscoverabilityVisibility.NOBODY.name) return false
        val channelAllowed = when (channel) {
            DiscoverySearchChannel.EMAIL -> snap.child("searchableByEmail").getValue(Boolean::class.java) ?: false
            DiscoverySearchChannel.PHONE -> snap.child("searchableByPhone").getValue(Boolean::class.java) ?: false
            DiscoverySearchChannel.CONTACT_DISCOVERY -> snap.child("contactDiscoveryEnabled").getValue(Boolean::class.java) ?: false
            DiscoverySearchChannel.USERNAME, DiscoverySearchChannel.AUTO -> snap.child("searchableByUsername").getValue(Boolean::class.java) ?: false
        }
        if (!channelAllowed) return false
        fetchVisibleAvatarForDiscovery(targetUid)
        return true
    }

    private suspend fun parseSanitizedDiscoveryResults(json: JSONObject, blockedIds: Set<String>): List<Contact> {
        val arr = json.optJSONArray("results") ?: return emptyList()
        val list = mutableListOf<Contact>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val uid = obj.optString("uid").trim()
            if (uid.isBlank() || uid == currentUserId || uid in blockedIds) continue
            val displayName = PublicIdentityUtils.resolvePublicDisplayName(
                obj.optString("displayName"),
                internalUid = uid
            )
            val username = obj.optString("username").trim().removePrefix("@")
            val avatarSeed = PublicIdentityUtils.opaqueAvatarSeed(uid, obj.optString("avatarSeed"))
            val avatarBase64 = obj.optString("avatarPhotoBase64").trim()
            if (avatarBase64.isNotBlank()) {
                val savedPath = LocalMediaManager.savePeerAvatarFromBase64(context, uid, avatarBase64)
                if (savedPath != null) {
                    _contactAvatarPhotos.value += (uid to savedPath)
                }
            } else if (repository.getContact(uid)?.isSaved != true) {
                LocalMediaManager.deletePeerAvatar(context, uid)
                _contactAvatarPhotos.value -= uid
            }
            val matchedBy = obj.optString("matchedBy").trim().uppercase()
            val matchHint = when (matchedBy) {
                "USERNAME" -> "Matched by username"
                "EMAIL" -> "Matched by email"
                "PHONE" -> "Matched by phone"
                "CONTACT_DISCOVERY" -> "Matched via contacts"
                else -> "Discoverable user"
            }
            val safeHandle = PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = if (username.isNotBlank()) "@$username" else "",
                username = username,
                internalUid = uid
            )

            // Zero PII: email & phoneNumber are NEVER populated from public search responses.
            list.add(
                Contact(
                    id = uid,
                    name = displayName,
                    phoneOrHandle = safeHandle,
                    email = "",
                    phoneNumber = "",
                    statusMessage = matchHint,
                    avatarSeed = avatarSeed,
                    isOnline = false,
                    isSaved = false,
                    isBlocked = false
                )
            )
        }
        return list
    }

    /**
     * Backend-enforced discovery search via Cloud Functions with privacy-preserving RTDB
     * hashed-index fallback when Cloud Functions endpoints return HTTP 404.
     */
    suspend fun searchUsersByEmailOrPhone(
        rawQuery: String,
        channel: DiscoverySearchChannel = DiscoverySearchChannel.AUTO
    ): List<Contact> {
        if (isBlockedBySystemDisable() || !isFeatureEnabled(SystemFeature.PEOPLE_SEARCH)) {
            return emptyList()
        }
        val query = rawQuery.trim()
        if (query.isBlank()) return emptyList()

        val payload = JSONObject()
            .put("query", query)
            .put("channel", channel.name)

        val results = try {
            val response = postJsonToBackend("searchDiscoverableUsers", payload)
            val blockedIds = repository.getBlockedContactIds()
            parseSanitizedDiscoveryResults(response, blockedIds)
        } catch (_: BackendEndpointUnavailableException) {
            searchUsersViaRtdbIndex(query, channel)
        }
        logUserActivity("USER_SEARCH", "Backend discovery (${channel.name}, ${results.size} match)")
        return results
    }

    /**
     * Batch contact-based discovery via Cloud Functions with privacy-preserving RTDB
     * hashed-index fallback when Cloud Functions endpoints return HTTP 404.
     */
    suspend fun discoverContactsFromAddressBook(identifiers: List<Pair<String, String>>): List<Contact> {
        if (identifiers.isEmpty() || isBlockedBySystemDisable() || !isFeatureEnabled(SystemFeature.PEOPLE_SEARCH)) {
            return emptyList()
        }
        val blockedIds = repository.getBlockedContactIds()
        val combined = LinkedHashMap<String, Contact>()

        try {
            identifiers.chunked(50).forEach { chunk ->
                val arr = JSONArray()
                chunk.forEach { (type, value) ->
                    if (value.isNotBlank()) {
                        arr.put(JSONObject().put("type", type).put("value", value.trim()))
                    }
                }
                if (arr.length() == 0) return@forEach
                val response = postJsonToBackend("discoverContacts", JSONObject().put("identifiers", arr))
                parseSanitizedDiscoveryResults(response, blockedIds).forEach { c ->
                    combined[c.id] = c
                }
            }
            return combined.values.toList()
        } catch (_: BackendEndpointUnavailableException) {
            return discoverContactsViaRtdbIndex(identifiers, blockedIds)
        }
    }

    /**
     * Re-verifies a cached remote search result right before saving/connecting,
     * preventing stale cached search results from exposing newly hidden or blocked users.
     */
    suspend fun verifyTargetDiscoverable(
        targetUid: String,
        channel: DiscoverySearchChannel = DiscoverySearchChannel.USERNAME
    ): Boolean {
        if (isBlockedBySystemDisable() || !isFeatureEnabled(SystemFeature.PEOPLE_SEARCH)) return false
        if (targetUid.isBlank() || targetUid == currentUserId) return false
        if (targetUid in repository.getBlockedContactIds()) return false
        return try {
            val payload = JSONObject()
                .put("targetUid", targetUid)
                .put("channel", channel.name)
            val response = postJsonToBackend("verifyDiscoverableTarget", payload)
            val discoverable = response.optBoolean("discoverable", false)
            val profile = response.optJSONObject("profile")
            val avatarBase64 = profile?.optString("avatarPhotoBase64")?.trim().orEmpty()
            if (!discoverable || avatarBase64.isBlank()) {
                if (repository.getContact(targetUid)?.isSaved != true) {
                    LocalMediaManager.deletePeerAvatar(context, targetUid)
                    _contactAvatarPhotos.value -= targetUid
                }
            } else {
                val savedPath = LocalMediaManager.savePeerAvatarFromBase64(context, targetUid, avatarBase64)
                if (savedPath != null) {
                    _contactAvatarPhotos.value += (targetUid to savedPath)
                }
            }
            discoverable
        } catch (_: BackendEndpointUnavailableException) {
            verifyTargetDiscoverableViaRtdb(targetUid, channel)
        }
    }

    fun refreshPresenceVisibility() {
        if (currentUserId.isEmpty() || isCurrentUserSuperAdmin) return
        scope.launch {
            try {
                val userPresence = presenceRef?.child(currentUserId) ?: return@launch
                val shareOnline = !ConnectApp.isInitialized || ConnectApp.instance.chatPreferences.shareOnlineStatus.value
                val shareLastSeen = !ConnectApp.isInitialized || ConnectApp.instance.chatPreferences.shareLastSeen.value
                val isConnected = _connectionStatus.value == FirebaseConnectionStatus.CONNECTED
                userPresence.child("online").setValue(isConnected && shareOnline)
                if (shareLastSeen) {
                    userPresence.child("lastSeen").setValue(System.currentTimeMillis())
                }
            } catch (_: Exception) {}
        }
    }

    private fun setupPresence() {
        if (currentUserId.isEmpty()) return
        try {
            val userPresence = presenceRef?.child(currentUserId) ?: return
            val connectedRef = database?.getReference(".info/connected") ?: return

            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val connected = snapshot.getValue(Boolean::class.java) ?: false
                    if (connected) {
                        _connectionStatus.value = FirebaseConnectionStatus.CONNECTED
                        val shareOnline = !ConnectApp.isInitialized || ConnectApp.instance.chatPreferences.shareOnlineStatus.value
                        val shareLastSeen = !ConnectApp.isInitialized || ConnectApp.instance.chatPreferences.shareLastSeen.value
                        userPresence.child("online").setValue(shareOnline)
                        if (shareLastSeen) {
                            userPresence.child("lastSeen").setValue(System.currentTimeMillis())
                            userPresence.child("lastSeen").onDisconnect().setValue(System.currentTimeMillis())
                        }
                        userPresence.child("online").onDisconnect().setValue(false)
                    } else {
                        _connectionStatus.value = FirebaseConnectionStatus.CONNECTING
                    }
                }

                override fun onCancelled(error: DatabaseError) {
                    _connectionStatus.value = FirebaseConnectionStatus.OFFLINE_STANDBY
                }
            }
            connectedListener = listener
            connectedRef.addValueEventListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Presence setup error: ${e.message}")
        }
    }

    private fun listenForTransitMessages() {
        if (currentUserId.isEmpty()) return
        try {
            val myInboxRef = transitRef?.child(currentUserId) ?: return
            transitInboxRef = myInboxRef
            val listener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    scope.launch {
                        try {
                            val id = snapshot.child("id").getValue(String::class.java) ?: UUID.randomUUID().toString()
                            val convId = snapshot.child("conversationId").getValue(String::class.java) ?: "conv_unknown"
                            val isGroup = snapshot.child("isGroup").getValue(Boolean::class.java) ?: false
                            val groupId = snapshot.child("groupId").getValue(String::class.java)?.trim().orEmpty()
                            val groupName = snapshot.child("groupName").getValue(String::class.java)?.trim()
                            val senderId = snapshot.child("senderId").getValue(String::class.java) ?: "unknown"
                            val senderName = snapshot.child("senderName").getValue(String::class.java)
                            val senderHandle = snapshot.child("senderHandle").getValue(String::class.java)
                            val senderType = snapshot.child("senderType").getValue(String::class.java) ?: "HUMAN"
                            val botId = snapshot.child("botId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                            val botOwnerAdminId = snapshot.child("botOwnerAdminId").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                            val senderDisplayName = snapshot.child("senderDisplayName").getValue(String::class.java)?.takeIf { it.isNotBlank() }
                                ?: senderName?.takeIf { it.isNotBlank() }
                            val isAnnouncement = snapshot.child("isAnnouncement").getValue(Boolean::class.java) ?: false
                            val content = snapshot.child("content").getValue(String::class.java) ?: ""
                            val typeStr = snapshot.child("type").getValue(String::class.java) ?: "TEXT"
                            val timestamp = snapshot.child("timestamp").getValue(Long::class.java) ?: System.currentTimeMillis()
                            val resolvedTargetConvId = if (isGroup && groupId.isNotBlank()) "grp_$groupId" else convId

                            if (typeStr == "REVOKE") {
                                if (content.isNotBlank()) {
                                    revokedMessageIds.add(content)
                                    repository.deleteMessageByRemoteRevoke(targetMessageId = content, senderId = senderId)
                                }
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            if (typeStr == "STATUS_DELETE") {
                                if (content.isNotBlank()) {
                                    repository.deleteRemoteStatus(statusId = content, ownerId = senderId)
                                }
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            if (typeStr == "RECEIPT_DELIVERED") {
                                val deliveredIds = content.split(",")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                if (deliveredIds.isNotEmpty()) {
                                    repository.updateMessagesStatus(deliveredIds, MessageStatus.DELIVERED)
                                }
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            if (typeStr == "RECEIPT_READ") {
                                val readIds = content.split(",")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                val allowReadReceipts = !ConnectApp.isInitialized ||
                                    ConnectApp.instance.chatPreferences.sendReadReceipts.value
                                if (readIds.isNotEmpty() && allowReadReceipts) {
                                    repository.updateMessagesStatus(readIds, MessageStatus.READ)
                                }
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            if (typeStr == "EDIT_MESSAGE") {
                                val targetMessageId = snapshot.child("targetMessageId").getValue(String::class.java)
                                    ?.trim().orEmpty()
                                val editedAt = snapshot.child("editedAt").getValue(Long::class.java) ?: timestamp
                                val senderContact = if (isGroup) null else repository.getContact(senderId)
                                if (targetMessageId.isNotBlank() && content.isNotBlank() && senderContact?.isBlocked != true) {
                                    repository.applyRemoteMessageEdit(
                                        messageId = targetMessageId,
                                        senderId = senderId,
                                        newContent = content,
                                        editedAt = editedAt
                                    )
                                }
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            if (typeStr == "REACTION_SET" || typeStr == "REACTION_REMOVE") {
                                val targetMessageId = snapshot.child("targetMessageId").getValue(String::class.java)
                                    ?.trim().orEmpty().ifBlank { content.trim() }
                                val senderContact = if (isGroup) null else repository.getContact(senderId)
                                if (targetMessageId.isNotBlank() && senderContact?.isBlocked != true) {
                                    val emoji = if (typeStr == "REACTION_REMOVE") {
                                        null
                                    } else {
                                        snapshot.child("reactionEmoji").getValue(String::class.java)
                                            ?.trim()?.takeIf { it.isNotBlank() }
                                            ?: content.trim().takeIf { it.isNotBlank() && it != targetMessageId }
                                    }
                                    val safeHandle = PublicIdentityUtils.resolvePublicHandle(senderHandle, internalUid = senderId)
                                    val reactorName = PublicIdentityUtils.resolvePublicDisplayName(
                                        senderDisplayName ?: senderName,
                                        fallback = senderContact?.name?.takeIf { it.isNotBlank() }
                                            ?: safeHandle.takeIf { it.isNotBlank() }
                                            ?: PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME,
                                        internalUid = senderId
                                    )
                                    repository.applyRemoteReaction(
                                        messageId = targetMessageId,
                                        fallbackConversationId = resolvedTargetConvId,
                                        reactorId = senderId,
                                        reactorName = reactorName,
                                        emoji = emoji,
                                        timestamp = timestamp
                                    )
                                }
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            if (id in revokedMessageIds) {
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            val replyToMessageId = snapshot.child("replyToMessageId").getValue(String::class.java)
                                ?.trim()?.takeIf { it.isNotBlank() }
                            val replySenderName = snapshot.child("replySenderName").getValue(String::class.java)
                                ?.trim()?.takeIf { it.isNotBlank() }
                            val replyPreview = snapshot.child("replyPreview").getValue(String::class.java)
                                ?.trim()?.takeIf { it.isNotBlank() }
                            val replyTypeStr = snapshot.child("replyType").getValue(String::class.java)
                                ?.trim()?.takeIf { it.isNotBlank() }
                            val replyType = replyTypeStr?.let { runCatching { MessageType.valueOf(it) }.getOrNull() }
                            val isForwarded = snapshot.child("isForwarded").getValue(Boolean::class.java) ?: false
                            val forwardedFromName = snapshot.child("forwardedFromName").getValue(String::class.java)
                                ?.trim()?.takeIf { it.isNotBlank() }

                            val mediaDuration = snapshot.child("mediaDurationSeconds").getValue(Long::class.java)?.toInt()
                            val mediaFileName = snapshot.child("mediaFileName").getValue(String::class.java)
                            val mediaMimeType = snapshot.child("mediaMimeType").getValue(String::class.java)
                            val mediaSizeBytes = snapshot.child("mediaSizeBytes").getValue(Long::class.java)
                            val mediaBase64 = snapshot.child("mediaBase64").getValue(String::class.java)
                            val mediaGzipped = snapshot.child("mediaGzipped").getValue(Boolean::class.java) ?: false

                            val storedMedia = if (!mediaBase64.isNullOrBlank()) {
                                LocalMediaManager.saveBase64ToLocalVault(
                                    context = context,
                                    messageId = id,
                                    fileName = mediaFileName,
                                    mimeType = mediaMimeType,
                                    base64Payload = mediaBase64,
                                    isGzipped = mediaGzipped
                                )
                            } else {
                                null
                            }

                            if (typeStr.startsWith("STATUS_")) {
                                val statusType = when (typeStr) {
                                    "STATUS_IMAGE" -> StatusMediaType.IMAGE
                                    "STATUS_VIDEO" -> StatusMediaType.VIDEO
                                    else -> StatusMediaType.TEXT
                                }
                                val bgHex = if (statusType == StatusMediaType.TEXT) {
                                    mediaFileName?.takeIf { it.startsWith("#") } ?: "#00897B"
                                } else {
                                    "#10181D"
                                }
                                val safeSenderHandle = PublicIdentityUtils.resolvePublicHandle(senderHandle, internalUid = senderId)
                                val statusItem = StatusItem(
                                    id = id,
                                    ownerId = senderId,
                                    ownerName = PublicIdentityUtils.resolvePublicDisplayName(
                                        senderName,
                                        fallback = safeSenderHandle.ifBlank { PublicIdentityUtils.DEFAULT_PUBLIC_DISPLAY_NAME },
                                        internalUid = senderId
                                    ),
                                    ownerHandle = safeSenderHandle,
                                    ownerAvatarSeed = PublicIdentityUtils.opaqueAvatarSeed(senderId),
                                    mediaType = statusType,
                                    textContent = if (statusType == StatusMediaType.TEXT) content else "",
                                    caption = if (statusType != StatusMediaType.TEXT) content else "",
                                    backgroundColorHex = bgHex,
                                    mediaLocalPath = storedMedia?.localPath,
                                    mediaMimeType = storedMedia?.mimeType ?: mediaMimeType,
                                    mediaSizeBytes = storedMedia?.sizeBytes ?: mediaSizeBytes,
                                    mediaDurationSeconds = storedMedia?.durationSeconds ?: mediaDuration,
                                    timestamp = timestamp,
                                    expiresAt = timestamp + 24L * 60L * 60L * 1000L,
                                    isViewed = false
                                )
                                repository.receiveIncomingStatus(statusItem, senderName, senderHandle)
                                snapshot.ref.removeValue()
                                Log.d(TAG, "Pruned transient status from Firebase: $id")
                                return@launch
                            }

                            val msg = Message(
                                id = id,
                                conversationId = resolvedTargetConvId,
                                senderId = senderId,
                                receiverId = currentUserId,
                                content = content,
                                type = try { MessageType.valueOf(typeStr) } catch (_: Exception) { MessageType.TEXT },
                                timestamp = timestamp,
                                mediaDurationSeconds = storedMedia?.durationSeconds ?: mediaDuration,
                                mediaLocalPath = storedMedia?.localPath,
                                mediaFileName = storedMedia?.fileName ?: mediaFileName,
                                mediaMimeType = storedMedia?.mimeType ?: mediaMimeType,
                                mediaSizeBytes = storedMedia?.sizeBytes ?: mediaSizeBytes,
                                isDeviceOnly = true,
                                replyToMessageId = replyToMessageId,
                                replySenderName = replySenderName,
                                replyPreview = replyPreview,
                                replyType = replyType,
                                isForwarded = isForwarded,
                                forwardedFromName = forwardedFromName,
                                senderType = senderType,
                                botId = botId,
                                botOwnerAdminId = botOwnerAdminId,
                                senderDisplayName = senderDisplayName,
                                isAnnouncement = isAnnouncement,
                                groupId = groupId.takeIf { isGroup && it.isNotBlank() }
                            )

                            if (isGroup && groupId.isNotBlank()) {
                                repository.receiveIncomingGroupMessage(
                                    message = msg,
                                    groupId = groupId,
                                    groupName = groupName
                                )
                                if (ConnectApp.isInitialized) {
                                    ConnectApp.instance.onIncomingGroupMessageArrived(
                                        groupId = groupId,
                                        groupName = groupName,
                                        message = msg,
                                        senderName = senderDisplayName ?: senderName
                                    )
                                }
                                snapshot.ref.removeValue()
                                Log.d(TAG, "Pruned transient group message from Firebase: $id")
                                return@launch
                            }

                            // 1. Check if blocked before storing or notifying (1:1 messages only)
                            val senderContact = repository.getContact(senderId)
                            if (senderContact?.isBlocked == true) {
                                LocalMediaManager.deleteLocalVaultFile(context, storedMedia?.localPath)
                                snapshot.ref.removeValue()
                                return@launch
                            }

                            // 2. Write message & sender handle (email/mobile) to on-device local database
                            repository.receiveIncomingMessage(msg, senderName, senderHandle)

                            val resolvedConvId = repository.getConversationIdForContact(senderId) ?: convId

                            // Acknowledge delivery to the sender immediately
                            if (senderId != currentUserId && senderId != "unknown" && senderType == "HUMAN") {
                                sendDeliveryReceipt(resolvedConvId, senderId, id)
                            }

                            // Trigger sound, lockscreen alert, and screen wake if not actively reading this chat
                            if (ConnectApp.isInitialized) {
                                ConnectApp.instance.onIncomingMessageArrived(
                                    message = msg.copy(conversationId = resolvedConvId),
                                    senderName = senderName,
                                    senderHandle = senderHandle
                                )
                            }

                            // Clear any live draft bubble from this sender now that the permanent message arrived
                            if (_incomingLiveDrafts.value.containsKey(senderId)) {
                                _incomingLiveDrafts.value -= senderId
                            }

                            // 2. CRITICAL: Instantly delete message from Firebase to ensure zero cloud retention
                            snapshot.ref.removeValue()
                            Log.d(TAG, "Pruned transient message from Firebase: $id")
                        } catch (e: Exception) {
                            Log.e(TAG, "Error processing incoming transit message", e)
                        }
                    }
                }

                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
                override fun onChildRemoved(snapshot: DataSnapshot) {}
                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Transit listener cancelled: ${error.message}")
                }
            }
            transitListener = listener
            myInboxRef.addChildEventListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Transit listener setup failed: ${errorMessage(e)}")
        }
    }

    private fun listenForLiveText() {
        if (currentUserId.isEmpty()) return
        try {
            val myLiveRef = liveRef?.child(currentUserId) ?: return
            liveInboxRef = myLiveRef
            val listener = object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val updated = mutableMapOf<String, LiveTextDraft>()
                    val now = System.currentTimeMillis()
                    for (child in snapshot.children) {
                        val senderId = child.child("senderId").getValue(String::class.java) ?: child.key ?: continue
                        val text = child.child("text").getValue(String::class.java).orEmpty()
                        val ts = child.child("timestamp").getValue(Long::class.java) ?: now
                        // Ignore empty or stale (> 2 min) ephemeral live streams
                        if (text.isNotBlank() && (now - ts) < 120_000L) {
                            updated[senderId] = LiveTextDraft(
                                senderId = senderId,
                                senderName = child.child("senderName").getValue(String::class.java) ?: "ZeroTrace User",
                                conversationId = child.child("conversationId").getValue(String::class.java) ?: "conv_$senderId",
                                text = text,
                                timestamp = ts
                            )
                        }
                    }
                    _incomingLiveDrafts.value = updated
                }

                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Live text listener cancelled: ${error.message}")
                }
            }
            liveListener = listener
            myLiveRef.addValueEventListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Live text listener setup failed: ${errorMessage(e)}")
        }
    }

    fun publishLiveText(recipientId: String, conversationId: String, text: String) {
        if (isDemoContact(recipientId) || isBlockedBySystemDisable() || !isFeatureEnabled(SystemFeature.LIVE_TYPING)) {
            return
        }
        val mod = _currentUserModeration.value
        if (mod.isSuspended || !mod.canSendMessages) {
            return
        }
        scope.launch {
            try {
                if (currentUserId.isBlank()) return@launch
                ensureDatabaseInitialized()
                val slotRef = liveRef?.child(recipientId)?.child(currentUserId) ?: return@launch
                if (text.isBlank()) {
                    slotRef.removeValue()
                } else {
                    val payload = mapOf(
                        "senderId" to currentUserId,
                        "senderName" to currentUserName.ifBlank { "ZeroTrace User" },
                        "conversationId" to conversationId,
                        "text" to text.take(4000),
                        "timestamp" to System.currentTimeMillis()
                    )
                    slotRef.onDisconnect().removeValue()
                    slotRef.setValue(payload)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to publish live text: ${e.message}")
            }
        }
    }

    fun clearLiveText(recipientId: String) {
        if (isDemoContact(recipientId)) {
            return
        }
        scope.launch {
            try {
                if (currentUserId.isBlank()) return@launch
                liveRef?.child(recipientId)?.child(currentUserId)?.removeValue()
            } catch (_: Exception) {}
        }
    }

    private fun isDemoContact(contactId: String): Boolean =
        contactId == "c_sarah" || contactId == "c_connect_team" || contactId == "c_alex"

    private fun errorMessage(e: Exception): String = e.message ?: "unknown"

    fun sendTransitMessage(message: Message, recipientId: String) {
        if (isBlockedBySystemDisable() || !isFeatureEnabled(SystemFeature.MESSAGING)) {
            Log.w(TAG, "Blocked sendTransitMessage: messaging disabled by administrator")
            return
        }
        if (message.isForwarded && !isFeatureEnabled(SystemFeature.MESSAGE_FORWARDING)) {
            Log.w(TAG, "Blocked sendTransitMessage: forwarding disabled by administrator")
            return
        }
        val isVoiceNote = message.type == MessageType.AUDIO && message.mediaDurationSeconds != null
        if (isVoiceNote && !isFeatureEnabled(SystemFeature.VOICE_MESSAGES)) {
            Log.w(TAG, "Blocked sendTransitMessage: voice messages disabled by administrator")
            return
        }
        val isMediaAttachment = message.type in setOf(MessageType.IMAGE, MessageType.VIDEO, MessageType.FILE) ||
            (message.type == MessageType.AUDIO && message.mediaDurationSeconds == null)
        if (isMediaAttachment && !isFeatureEnabled(SystemFeature.MEDIA_SHARING)) {
            Log.w(TAG, "Blocked sendTransitMessage: media sharing disabled by administrator")
            return
        }
        val mod = _currentUserModeration.value
        if (mod.isSuspended || !mod.canSendMessages) {
            Log.w(TAG, "Blocked sendTransitMessage due to moderation restriction")
            return
        }
        scope.launch {
            try {
                // For built-in local demo contacts, simulate SENT -> DELIVERED -> READ + smart auto-reply
                if (isDemoContact(recipientId)) {
                    kotlinx.coroutines.delay(250)
                    repository.updateMessagesStatus(listOf(message.id), MessageStatus.SENT)
                    kotlinx.coroutines.delay(450)
                    repository.updateMessagesStatus(listOf(message.id), MessageStatus.DELIVERED)
                    kotlinx.coroutines.delay(650)
                    val allowRead = !ConnectApp.isInitialized ||
                        ConnectApp.instance.chatPreferences.sendReadReceipts.value
                    if (allowRead) {
                        repository.updateMessagesStatus(listOf(message.id), MessageStatus.READ)
                    }
                    simulateBotResponseIfApplicable(message)
                    return@launch
                }

                ensureDatabaseInitialized()
                val ref = transitRef?.child(recipientId)?.child(message.id)
                if (ref != null) {
                    val sender = repository.getCurrentUser()
                    val effectiveUid = currentUserId.ifBlank { sender.id }
                    val senderHandle = PublicIdentityUtils.resolvePublicHandle(
                        phoneOrHandle = currentUserHandle.ifBlank { sender.phoneOrHandle },
                        email = currentUserEmail,
                        phoneNumber = currentUserPhone,
                        internalUid = effectiveUid
                    )
                    val map = mutableMapOf<String, Any>(
                        "id" to message.id,
                        "conversationId" to message.conversationId,
                        "senderId" to (currentUserId.ifBlank { sender.id }),
                        "senderName" to sender.name,
                        "senderHandle" to senderHandle,
                        "receiverId" to recipientId,
                        "content" to message.content,
                        "type" to message.type.name,
                        "timestamp" to message.timestamp
                    )
                    message.mediaDurationSeconds?.let { map["mediaDurationSeconds"] = it }
                    message.mediaFileName?.let { map["mediaFileName"] = it.take(255) }
                    message.mediaMimeType?.let { map["mediaMimeType"] = it.take(128) }
                    message.mediaSizeBytes?.let { map["mediaSizeBytes"] = it }
                    message.replyToMessageId?.let { map["replyToMessageId"] = it.take(128) }
                    message.replySenderName?.let { map["replySenderName"] = it.take(120) }
                    message.replyPreview?.let { map["replyPreview"] = it.take(300) }
                    message.replyType?.let { map["replyType"] = it.name }
                    if (message.isForwarded) {
                        map["isForwarded"] = true
                        message.forwardedFromName?.let { map["forwardedFromName"] = it.take(120) }
                    }
                    if (!message.mediaLocalPath.isNullOrBlank()) {
                        LocalMediaManager.encodeForTransit(message.mediaLocalPath, message.mediaMimeType)
                            ?.let { payload ->
                                map["mediaBase64"] = payload.base64
                                if (payload.isGzipped) {
                                    map["mediaGzipped"] = true
                                }
                            }
                    }
                    ref.setValue(map).await()
                    repository.updateMessagesStatus(listOf(message.id), MessageStatus.SENT)
                    logUserActivity("MESSAGE_SENT", "Dispatched ${message.type.name} message")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to relay via Firebase: ${e.message}")
            }
        }
    }

    private suspend fun sendDeliveryReceipt(conversationId: String, recipientId: String, messageId: String) {
        if (recipientId.isBlank() || isDemoContact(recipientId) || recipientId == currentUserId) return
        try {
            ensureDatabaseInitialized()
            val receiptId = "rcpt_deliv_$messageId"
            val ref = transitRef?.child(recipientId)?.child(receiptId) ?: return
            val sender = repository.getCurrentUser()
            val effectiveUid = currentUserId.ifBlank { sender.id }
            val senderHandle = PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = currentUserHandle.ifBlank { sender.phoneOrHandle },
                email = currentUserEmail,
                phoneNumber = currentUserPhone,
                internalUid = effectiveUid
            )
            val map = mapOf(
                "id" to receiptId,
                "conversationId" to conversationId,
                "senderId" to (currentUserId.ifBlank { sender.id }),
                "senderName" to sender.name,
                "senderHandle" to senderHandle,
                "receiverId" to recipientId,
                "content" to messageId,
                "type" to "RECEIPT_DELIVERED",
                "timestamp" to System.currentTimeMillis()
            )
            ref.setValue(map).await()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to send delivery receipt: ${e.message}")
        }
    }

    fun sendReadReceiptsForConversation(conversationId: String, peerId: String) {
        scope.launch {
            try {
                val readIds = repository.markIncomingMessagesReadAndGetIds(conversationId, peerId)
                if (readIds.isEmpty() || peerId.isBlank() || isDemoContact(peerId) || peerId == currentUserId) {
                    return@launch
                }
                val allowSend = !ConnectApp.isInitialized ||
                    ConnectApp.instance.chatPreferences.sendReadReceipts.value
                if (!allowSend) return@launch

                ensureDatabaseInitialized()
                val sender = repository.getCurrentUser()
                val effectiveUid = currentUserId.ifBlank { sender.id }
                val senderHandle = PublicIdentityUtils.resolvePublicHandle(
                    phoneOrHandle = currentUserHandle.ifBlank { sender.phoneOrHandle },
                    email = currentUserEmail,
                    phoneNumber = currentUserPhone,
                    internalUid = effectiveUid
                )

                readIds.chunked(150).forEach { chunk ->
                    val receiptId = "rcpt_read_${UUID.randomUUID()}"
                    val ref = transitRef?.child(peerId)?.child(receiptId) ?: return@forEach
                    val map = mapOf(
                        "id" to receiptId,
                        "conversationId" to conversationId,
                        "senderId" to (currentUserId.ifBlank { sender.id }),
                        "senderName" to sender.name,
                        "senderHandle" to senderHandle,
                        "receiverId" to peerId,
                        "content" to chunk.joinToString(","),
                        "type" to "RECEIPT_READ",
                        "timestamp" to System.currentTimeMillis()
                    )
                    runCatching { ref.setValue(map).await() }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to send read receipt: ${e.message}")
            }
        }
    }

    fun sendRevokeMessage(targetMessageId: String, conversationId: String, recipientId: String) {
        if (recipientId == "c_sarah" || recipientId == "c_connect_team" || recipientId == "c_alex") {
            return
        }
        scope.launch {
            try {
                ensureDatabaseInitialized()
                val revokeId = "revoke_$targetMessageId"
                val ref = transitRef?.child(recipientId)?.child(revokeId) ?: return@launch
                val sender = repository.getCurrentUser()
                val effectiveUid = currentUserId.ifBlank { sender.id }
                val senderHandle = PublicIdentityUtils.resolvePublicHandle(
                    phoneOrHandle = currentUserHandle.ifBlank { sender.phoneOrHandle },
                    email = currentUserEmail,
                    phoneNumber = currentUserPhone,
                    internalUid = effectiveUid
                )
                val map = mapOf(
                    "id" to revokeId,
                    "conversationId" to conversationId,
                    "senderId" to (currentUserId.ifBlank { sender.id }),
                    "senderName" to sender.name,
                    "senderHandle" to senderHandle,
                    "receiverId" to recipientId,
                    "content" to targetMessageId,
                    "type" to "REVOKE",
                    "timestamp" to System.currentTimeMillis()
                )
                ref.setValue(map)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to send revoke command: ${e.message}")
            }
        }
    }

    suspend fun sendMessageEdit(
        messageId: String,
        conversationId: String,
        recipientId: String,
        newContent: String,
        editedAt: Long
    ): Result<Unit> {
        if (isBlockedBySystemDisable()) {
            return Result.failure(IllegalStateException("App is currently disabled by administrator."))
        }
        if (!isFeatureEnabled(SystemFeature.MESSAGE_EDITING)) {
            return Result.failure(IllegalStateException("Message editing is disabled by administrator."))
        }
        val mod = _currentUserModeration.value
        if (mod.isSuspended || !mod.canSendMessages) {
            return Result.failure(IllegalStateException("Messaging is restricted for this account."))
        }
        if (isDemoContact(recipientId)) {
            return Result.success(Unit)
        }
        return runCatching {
            ensureDatabaseInitialized()
            val safeMsgKey = messageId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)
            val editTransitId = "edit_${safeMsgKey}_$editedAt"
            val ref = transitRef?.child(recipientId)?.child(editTransitId)
                ?: throw IllegalStateException("Firebase transit unavailable.")
            val sender = repository.getCurrentUser()
            val effectiveUid = currentUserId.ifBlank { sender.id }
            val senderHandle = PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = currentUserHandle.ifBlank { sender.phoneOrHandle },
                email = currentUserEmail,
                phoneNumber = currentUserPhone,
                internalUid = effectiveUid
            )
            val map = mapOf(
                "id" to editTransitId,
                "conversationId" to conversationId,
                "senderId" to (currentUserId.ifBlank { sender.id }),
                "senderName" to sender.name,
                "senderHandle" to senderHandle,
                "receiverId" to recipientId,
                "content" to newContent.take(10000),
                "type" to "EDIT_MESSAGE",
                "timestamp" to editedAt,
                "targetMessageId" to messageId.take(128),
                "editedAt" to editedAt
            )
            ref.setValue(map).await()
        }
    }

    suspend fun sendReactionUpdate(
        messageId: String,
        conversationId: String,
        recipientId: String,
        emoji: String?,
        timestamp: Long
    ): Result<Unit> {
        if (isBlockedBySystemDisable()) {
            return Result.failure(IllegalStateException("App is currently disabled by administrator."))
        }
        if (!isFeatureEnabled(SystemFeature.REACTIONS)) {
            return Result.failure(IllegalStateException("Emoji reactions are disabled by administrator."))
        }
        val mod = _currentUserModeration.value
        if (mod.isSuspended || !mod.canSendMessages) {
            return Result.failure(IllegalStateException("Messaging is restricted for this account."))
        }
        if (isDemoContact(recipientId)) {
            return Result.success(Unit)
        }
        return runCatching {
            ensureDatabaseInitialized()
            val sender = repository.getCurrentUser()
            val uid = currentUserId.ifBlank { sender.id }
            val senderHandle = PublicIdentityUtils.resolvePublicHandle(
                phoneOrHandle = currentUserHandle.ifBlank { sender.phoneOrHandle },
                email = currentUserEmail,
                phoneNumber = currentUserPhone,
                internalUid = uid
            )
            val safeMsgKey = messageId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64)
            val safeUid = uid.replace(Regex("[^A-Za-z0-9_-]"), "_").take(48)
            val transitId = "react_${safeMsgKey}_${safeUid}_$timestamp"
            val ref = transitRef?.child(recipientId)?.child(transitId)
                ?: throw IllegalStateException("Firebase transit unavailable.")
            val isRemoval = emoji.isNullOrBlank()
            val map = mutableMapOf<String, Any>(
                "id" to transitId,
                "conversationId" to conversationId,
                "senderId" to uid,
                "senderName" to sender.name,
                "senderHandle" to senderHandle,
                "receiverId" to recipientId,
                "content" to if (isRemoval) messageId else emoji.take(32),
                "type" to if (isRemoval) "REACTION_REMOVE" else "REACTION_SET",
                "timestamp" to timestamp,
                "targetMessageId" to messageId.take(128)
            )
            if (!isRemoval) {
                map["reactionEmoji"] = emoji.take(32)
            }
            ref.setValue(map).await()
        }
    }

    /**
     * Publishes a 24h status update exclusively to saved contacts via ephemeral Firebase transit.
     * Unsaved users never receive the status payload.
     */
    fun publishStatusToSavedContacts(status: StatusItem) {
        if (isBlockedBySystemDisable() || !isFeatureEnabled(SystemFeature.STATUS_STORIES)) {
            Log.w(TAG, "Blocked publishStatusToSavedContacts: status stories disabled by administrator")
            return
        }
        val mod = _currentUserModeration.value
        if (mod.isSuspended || !mod.canPostStatus) {
            Log.w(TAG, "Blocked publishStatusToSavedContacts due to moderation restriction")
            return
        }
        scope.launch {
            try {
                ensureDatabaseInitialized()
                val sender = repository.getCurrentUser()
                val senderId = currentUserId.ifBlank { sender.id }
                val senderHandle = PublicIdentityUtils.resolvePublicHandle(
                    phoneOrHandle = currentUserHandle.ifBlank { sender.phoneOrHandle },
                    email = currentUserEmail,
                    phoneNumber = currentUserPhone,
                    internalUid = senderId
                )

                val savedRecipients = repository.getSavedContacts()
                    .filter { it.id != senderId && it.id !in setOf("c_sarah", "c_connect_team", "c_alex") }
                if (savedRecipients.isEmpty()) return@launch

                val encodedPayload = if (!status.mediaLocalPath.isNullOrBlank()) {
                    LocalMediaManager.encodeForTransit(status.mediaLocalPath, status.mediaMimeType)
                } else {
                    null
                }

                val typeName = "STATUS_${status.mediaType.name}"
                val contentStr = if (status.mediaType == StatusMediaType.TEXT) {
                    status.textContent
                } else {
                    status.caption
                }
                val fileNameMeta = if (status.mediaType == StatusMediaType.TEXT) {
                    status.backgroundColorHex
                } else {
                    status.mediaLocalPath?.let { java.io.File(it).name } ?: "status_media"
                }

                for (recipient in savedRecipients) {
                    val ref = transitRef?.child(recipient.id)?.child("status_${status.id}") ?: continue
                    val map = mutableMapOf<String, Any>(
                        "id" to status.id,
                        "conversationId" to "status_feed",
                        "senderId" to senderId,
                        "senderName" to sender.name,
                        "senderHandle" to senderHandle,
                        "receiverId" to recipient.id,
                        "content" to contentStr,
                        "type" to typeName,
                        "timestamp" to status.timestamp,
                        "mediaFileName" to fileNameMeta.take(255),
                        "mediaMimeType" to (status.mediaMimeType ?: "text/plain").take(128)
                    )
                    status.mediaDurationSeconds?.let { map["mediaDurationSeconds"] = it }
                    status.mediaSizeBytes?.let { map["mediaSizeBytes"] = it }
                    encodedPayload?.let { payload ->
                        map["mediaBase64"] = payload.base64
                        if (payload.isGzipped) {
                            map["mediaGzipped"] = true
                        }
                    }
                    runCatching { ref.setValue(map).await() }
                }
                logUserActivity("STATUS_POSTED", "Shared ${status.mediaType.name} status (${savedRecipients.size} contacts)")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to publish status to saved contacts: ${e.message}")
            }
        }
    }

    fun revokeStatusFromSavedContacts(statusId: String) {
        scope.launch {
            try {
                ensureDatabaseInitialized()
                val sender = repository.getCurrentUser()
                val senderId = currentUserId.ifBlank { sender.id }
                val senderHandle = PublicIdentityUtils.resolvePublicHandle(
                    phoneOrHandle = currentUserHandle.ifBlank { sender.phoneOrHandle },
                    email = currentUserEmail,
                    phoneNumber = currentUserPhone,
                    internalUid = senderId
                )

                val savedRecipients = repository.getSavedContacts()
                    .filter { it.id != senderId && it.id !in setOf("c_sarah", "c_connect_team", "c_alex") }

                for (recipient in savedRecipients) {
                    val revokeId = "status_del_$statusId"
                    val ref = transitRef?.child(recipient.id)?.child(revokeId) ?: continue
                    val map = mapOf(
                        "id" to revokeId,
                        "conversationId" to "status_feed",
                        "senderId" to senderId,
                        "senderName" to sender.name,
                        "senderHandle" to senderHandle,
                        "receiverId" to recipient.id,
                        "content" to statusId,
                        "type" to "STATUS_DELETE",
                        "timestamp" to System.currentTimeMillis()
                    )
                    runCatching { ref.setValue(map) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to revoke status: ${e.message}")
            }
        }
    }

    private suspend fun simulateBotResponseIfApplicable(message: Message) {
        if (message.receiverId == "c_sarah" || message.receiverId == "c_connect_team") {
            kotlinx.coroutines.delay(1200)
            val replyText = when {
                message.content.contains("call", ignoreCase = true) ->
                    "I am ready! Tap the phone or camera icon at the top to start an audio or video call."
                message.content.contains("privacy", ignoreCase = true) || message.content.contains("storage", ignoreCase = true) ->
                    "Your messages are 100% saved on your device storage. Check the Vault tab to see database size and cloud retention metrics!"
                else ->
                    "Received! Notice this message was saved straight to your phone's SQLite storage with zero cloud retention."
            }
            val senderName = if (message.receiverId == "c_sarah") "Sarah Jenkins" else "ZeroTrace Security Bot"
            val senderHandle = if (message.receiverId == "c_sarah") "+1 555-0142" else "zerotrace.system"
            val reply = Message(
                id = UUID.randomUUID().toString(),
                conversationId = message.conversationId,
                senderId = message.receiverId,
                receiverId = currentUserId,
                content = replyText,
                type = MessageType.TEXT,
                timestamp = System.currentTimeMillis(),
                isDeviceOnly = true
            )
            repository.receiveIncomingMessage(reply, senderName, senderHandle)
        }
    }

    private fun listenForIncomingCalls() {
        if (currentUserId.isEmpty()) return
        try {
            val query = callsRef?.orderByChild("calleeId")?.equalTo(currentUserId) ?: return
            callsQueryRef = query
            val listener = object : ChildEventListener {
                override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                    if (isBlockedBySystemDisable() || !isFeatureEnabled(SystemFeature.CALLS)) return
                    val status = snapshot.child("status").getValue(String::class.java)
                    val ts = snapshot.child("timestamp").getValue(Long::class.java) ?: 0L
                    val isFresh = ts == 0L || (System.currentTimeMillis() - ts) < 120_000L
                    if (status == "RINGING" && isFresh) {
                        val callId = snapshot.key ?: return
                        val callerId = snapshot.child("callerId").getValue(String::class.java) ?: "Unknown"
                        val callerName = snapshot.child("callerName").getValue(String::class.java) ?: "Caller"
                        val callerHandle = snapshot.child("callerHandle").getValue(String::class.java) ?: ""
                        val callTypeStr = snapshot.child("callType").getValue(String::class.java) ?: "AUDIO"
                        if (callTypeStr == "VIDEO" && !isFeatureEnabled(SystemFeature.VIDEO_CALLS)) return

                        scope.launch {
                            val callerContact = repository.getContact(callerId)
                            if (callerContact?.isBlocked == true) {
                                return@launch
                            }
                            val incomingEvent = IncomingCallEvent(
                                callId = callId,
                                callerId = callerId,
                                callerName = callerName,
                                callType = if (callTypeStr == "VIDEO") CallType.VIDEO else CallType.AUDIO,
                                callerHandle = callerHandle
                            )
                            _incomingCall.value = incomingEvent
                            if (ConnectApp.isInitialized) {
                                ConnectApp.instance.notificationManager.showIncomingCallAlert(incomingEvent)
                            }
                        }
                    }
                }

                override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {
                    val status = snapshot.child("status").getValue(String::class.java)
                    if (status == "ENDED" || status == "DECLINED") {
                        if (_incomingCall.value?.callId == snapshot.key) {
                            _incomingCall.value = null
                            if (ConnectApp.isInitialized) {
                                ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
                            }
                        }
                    }
                }

                override fun onChildRemoved(snapshot: DataSnapshot) {
                    if (_incomingCall.value?.callId == snapshot.key) {
                        _incomingCall.value = null
                        if (ConnectApp.isInitialized) {
                            ConnectApp.instance.notificationManager.dismissIncomingCallAlert()
                        }
                    }
                }

                override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
                override fun onCancelled(error: DatabaseError) {
                    Log.w(TAG, "Calls listener cancelled: ${error.message}")
                }
            }
            callsListener = listener
            query.addChildEventListener(listener)
        } catch (e: Exception) {
            Log.w(TAG, "Calls listener setup failed: ${e.message}")
        }
    }

    private fun listenForGroupCallStreams() {
        val uid = currentUserId
        if (uid.isEmpty()) return
        runCatching {
            val sigRef = groupCallSignalsRef?.child(uid)
            if (sigRef != null) {
                groupCallSignalsUserRef = sigRef
                val sigListener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        if (isBlockedBySystemDisable() || !isFeatureEnabled(SystemFeature.CALLS)) {
                            _incomingGroupCall.value = null
                            if (ConnectApp.isInitialized) {
                                ConnectApp.instance.notificationManager.dismissIncomingGroupCallAlert()
                            }
                            return
                        }
                        val now = System.currentTimeMillis()
                        var latestSignal: GroupCallSignalEvent? = null
                        for (child in snapshot.children) {
                            val callId = child.child("callId").getValue(String::class.java) ?: child.key ?: continue
                            val groupId = child.child("groupId").getValue(String::class.java).orEmpty()
                            if (groupId.isBlank()) continue
                            val callTypeRaw = child.child("callType").getValue(String::class.java) ?: "AUDIO"
                            val callType = if (callTypeRaw == "VIDEO") GroupCallType.VIDEO else GroupCallType.AUDIO
                            if (callType == GroupCallType.VIDEO && !isFeatureEnabled(SystemFeature.VIDEO_CALLS)) continue
                            val statusRaw = child.child("status").getValue(String::class.java) ?: "RINGING"
                            val status = runCatching { GroupCallStatus.valueOf(statusRaw) }
                                .getOrDefault(GroupCallStatus.RINGING)
                            if (status.isTerminal()) continue
                            val expiresAt = child.child("expiresAt").getValue(Long::class.java) ?: 0L
                            val createdAt = child.child("createdAt").getValue(Long::class.java) ?: now
                            if (expiresAt > 0L && now > expiresAt) continue
                            if (latestSignal == null || createdAt >= latestSignal.createdAt) {
                                latestSignal = GroupCallSignalEvent(
                                    callId = callId,
                                    groupId = groupId,
                                    groupName = child.child("groupName").getValue(String::class.java)
                                        .orEmpty().ifBlank { "ZeroTrace Group" },
                                    callType = callType,
                                    inviterUid = child.child("inviterUid").getValue(String::class.java).orEmpty(),
                                    inviterName = child.child("inviterName").getValue(String::class.java)
                                        .orEmpty().ifBlank { "Group Member" },
                                    status = status,
                                    createdAt = createdAt,
                                    expiresAt = expiresAt
                                )
                            }
                        }
                        val prevId = _incomingGroupCall.value?.callId
                        _incomingGroupCall.value = latestSignal
                        if (ConnectApp.isInitialized) {
                            if (latestSignal != null) {
                                val alreadyInThisCall =
                                    ConnectApp.instance.groupCallManager.uiState.value.callInfo?.callId == latestSignal.callId
                                if (!alreadyInThisCall && prevId != latestSignal.callId) {
                                    ConnectApp.instance.notificationManager.showIncomingGroupCallAlert(latestSignal)
                                }
                            } else if (prevId != null) {
                                ConnectApp.instance.notificationManager.dismissIncomingGroupCallAlert()
                            }
                        }
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Log.w(TAG, "Group call signal listener cancelled: ${error.message}")
                    }
                }
                groupCallSignalsListener = sigListener
                sigRef.addValueEventListener(sigListener)
            }

            val activeRef = userGroupActiveCallsRef?.child(uid)
            if (activeRef != null) {
                groupActiveCallsUserRef = activeRef
                val activeListener = object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        val now = System.currentTimeMillis()
                        val banners = LinkedHashMap<String, GroupCallBannerInfo>()
                        for (child in snapshot.children) {
                            val groupId = child.child("groupId").getValue(String::class.java) ?: child.key ?: continue
                            val callId = child.child("callId").getValue(String::class.java).orEmpty()
                            if (callId.isBlank()) continue
                            val statusRaw = child.child("status").getValue(String::class.java) ?: "ACTIVE"
                            val status = runCatching { GroupCallStatus.valueOf(statusRaw) }
                                .getOrDefault(GroupCallStatus.ACTIVE)
                            val expiresAt = child.child("expiresAt").getValue(Long::class.java) ?: 0L
                            if (status.isTerminal() || (expiresAt > 0L && now > expiresAt)) continue
                            val callTypeRaw = child.child("callType").getValue(String::class.java) ?: "AUDIO"
                            banners[groupId] = GroupCallBannerInfo(
                                callId = callId,
                                groupId = groupId,
                                groupName = child.child("groupName").getValue(String::class.java).orEmpty(),
                                callType = if (callTypeRaw == "VIDEO") GroupCallType.VIDEO else GroupCallType.AUDIO,
                                status = status,
                                hostUid = child.child("hostUid").getValue(String::class.java).orEmpty(),
                                hostName = child.child("hostName").getValue(String::class.java).orEmpty(),
                                activeParticipantCount = child.child("activeParticipantCount").getValue(Int::class.java) ?: 0,
                                maxParticipants = child.child("maxParticipants").getValue(Int::class.java) ?: MAX_GROUP_CALL_PARTICIPANTS,
                                activeScreenShareUid = child.child("activeScreenShareUid").getValue(String::class.java).orEmpty(),
                                startedAt = child.child("startedAt").getValue(Long::class.java) ?: 0L,
                                expiresAt = expiresAt,
                                updatedAt = child.child("updatedAt").getValue(Long::class.java) ?: 0L
                            )
                        }
                        _activeGroupCallBanners.value = banners
                    }

                    override fun onCancelled(error: DatabaseError) {
                        Log.w(TAG, "Active group call banners listener cancelled: ${error.message}")
                    }
                }
                groupActiveCallsListener = activeListener
                activeRef.addValueEventListener(activeListener)
            }
        }
    }

    fun dismissIncomingGroupCallSignal() {
        _incomingGroupCall.value = null
    }

    fun dismissIncomingCall() {
        _incomingCall.value = null
    }

    fun ensureCallsReference(): DatabaseReference? {
        ensureDatabaseInitialized()
        return callsRef
    }

    fun getAuthenticatedUserId(): String = currentUserId

    fun getCallsReference(): DatabaseReference? = callsRef
}
