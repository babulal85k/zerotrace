package com.connect.chat.data.firebase

import android.content.Context
import android.util.Log
import com.connect.chat.ConnectApp
import com.connect.chat.data.local.LocalChatRepository
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.data.local.LocalMediaManager
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.DiscoverabilitySettings
import com.connect.chat.data.local.models.DiscoverabilityVisibility
import com.connect.chat.data.local.models.DiscoverySearchChannel
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.local.models.MessageStatus
import com.connect.chat.data.local.models.MessageType
import com.connect.chat.data.local.models.ProfilePhotoVisibility
import com.connect.chat.data.local.models.StatusItem
import com.connect.chat.data.local.models.StatusMediaType
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.ChildEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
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
    private var avatarsRef: DatabaseReference? = null

    @Volatile
    private var functionsBaseUrl: String = FirebaseTransitConfig().functionsBaseUrl

    private val _searchRevision = MutableStateFlow(0L)
    val searchRevision = _searchRevision.asStateFlow()

    private val _connectionStatus = MutableStateFlow(FirebaseConnectionStatus.CONNECTING)
    val connectionStatus = _connectionStatus.asStateFlow()

    private val _incomingCall = MutableStateFlow<IncomingCallEvent?>(null)
    val incomingCall = _incomingCall.asStateFlow()

    private val _incomingLiveDrafts = MutableStateFlow<Map<String, LiveTextDraft>>(emptyMap())
    val incomingLiveDrafts = _incomingLiveDrafts.asStateFlow()

    private val _adminUsers = MutableStateFlow<List<AdminRegisteredUser>>(emptyList())
    val adminUsers = _adminUsers.asStateFlow()

    private val _adminActivity = MutableStateFlow<List<AdminActivityEvent>>(emptyList())
    val adminActivity = _adminActivity.asStateFlow()

    private val _adminDashboardError = MutableStateFlow<String?>(null)
    val adminDashboardError = _adminDashboardError.asStateFlow()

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

    private val revokedMessageIds = Collections.synchronizedSet(mutableSetOf<String>())

    private var transitListener: ChildEventListener? = null
    private var transitInboxRef: DatabaseReference? = null
    private var liveListener: ValueEventListener? = null
    private var liveInboxRef: DatabaseReference? = null
    private var callsListener: ChildEventListener? = null
    private var callsQueryRef: com.google.firebase.database.Query? = null
    private var connectedListener: ValueEventListener? = null

    private var adminUsersListener: ValueEventListener? = null
    private var adminPresenceListener: ValueEventListener? = null
    private var adminActivityListener: ValueEventListener? = null
    private var adminActivityQuery: com.google.firebase.database.Query? = null
    private var cachedUsersSnapshot: DataSnapshot? = null
    private var cachedPresenceSnapshot: DataSnapshot? = null

    fun initialize(customDbUrl: String? = null) {
        scope.launch {
            ensureDatabaseInitialized(customDbUrl)
        }
    }

    @Synchronized
    private fun ensureDatabaseInitialized(customDbUrl: String? = null): Boolean {
        if (database != null && usersRef != null && transitRef != null && presenceRef != null && callsRef != null && liveRef != null && activityRef != null && blocksRef != null && contactsRef != null && avatarsRef != null) {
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
            avatarsRef = db.getReference("avatars")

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

            publishUserDirectoryEntry(uid, name, phoneOrHandle, cleanEmail, cleanPhone, cleanStatus, cleanAvatarSeed)
            pullRemoteDiscoverabilityIfPresent(uid)
            pullRemoteAvatarVisibilityIfPresent(uid)
            syncContactsAndBlocksToFirebase()
            setupPresence()
            listenForTransitMessages()
            listenForLiveText()
            listenForIncomingCalls()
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
        _connectionStatus.value = FirebaseConnectionStatus.DISCONNECTED
        ConnectBackgroundService.stop(context)
    }

    suspend fun deleteCurrentUserFromFirebase(uid: String) {
        ensureDatabaseInitialized()
        detachListeners()
        try {
            usersRef?.child(uid)?.removeValue()?.await()
        } catch (e: Exception) {
            Log.w(TAG, "Error deleting user directory node: ${e.message}")
        }
        try {
            presenceRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        try {
            transitRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        try {
            liveRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        try {
            blocksRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        try {
            contactsRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        try {
            avatarsRef?.child(uid)?.removeValue()?.await()
        } catch (_: Exception) {}
        isCurrentUserSuperAdmin = false
        currentUserId = ""
        currentUserEmail = ""
        currentUserPhone = ""
        _incomingLiveDrafts.value = emptyMap()
        _incomingCall.value = null
        _connectionStatus.value = FirebaseConnectionStatus.DISCONNECTED
        ConnectBackgroundService.stop(context)
    }

    private fun detachListeners() {
        try {
            transitListener?.let { listener -> transitInboxRef?.removeEventListener(listener) }
            liveListener?.let { listener -> liveInboxRef?.removeEventListener(listener) }
            callsListener?.let { listener -> callsQueryRef?.removeEventListener(listener) }
            connectedListener?.let { listener -> database?.getReference(".info/connected")?.removeEventListener(listener) }
            adminUsersListener?.let { listener -> usersRef?.removeEventListener(listener) }
            adminPresenceListener?.let { listener -> presenceRef?.removeEventListener(listener) }
            adminActivityListener?.let { listener -> adminActivityQuery?.removeEventListener(listener) }
        } catch (_: Exception) {}
        transitListener = null
        liveListener = null
        liveInboxRef = null
        callsListener = null
        connectedListener = null
        adminUsersListener = null
        adminPresenceListener = null
        adminActivityListener = null
        adminActivityQuery = null
        cachedUsersSnapshot = null
        cachedPresenceSnapshot = null
        _adminUsers.value = emptyList()
        _adminActivity.value = emptyList()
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
            }.onFailure { err ->
                _adminDashboardError.value = err.localizedMessage ?: "Failed to refresh Super Admin data."
            }
        }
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

    fun syncContactRelationship(peerId: String, approved: Boolean) {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin || peerId.isBlank() || peerId == uid || isDemoContact(peerId)) return
        _searchRevision.value++
        scope.launch {
            if (!ensureDatabaseInitialized()) return@launch
            val ref = contactsRef?.child(uid)?.child(peerId) ?: return@launch
            runCatching {
                if (approved) ref.setValue(true).await() else ref.removeValue().await()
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

    private suspend fun syncContactsAndBlocksToFirebase() {
        val uid = currentUserId
        if (uid.isBlank() || isCurrentUserSuperAdmin) return
        runCatching {
            val saved = repository.getSavedContacts()
                .filter { it.id != uid && !isDemoContact(it.id) && !it.isBlocked }
            val contactsMap = saved.associate { it.id to true }
            contactsRef?.child(uid)?.setValue(contactsMap.ifEmpty { null })?.await()

            val blockedIds = repository.getBlockedContactIds()
                .filter { it != uid && !isDemoContact(it) }
            val blocksMap = blockedIds.associateWith { true }
            blocksRef?.child(uid)?.setValue(blocksMap.ifEmpty { null })?.await()
        }.onFailure { err ->
            Log.w(TAG, "Failed initial contacts/blocks sync: ${err.message}")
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
            val cleanName = name.trim().ifBlank { "ZeroTrace User" }
            val cleanEmail = email.trim().lowercase()
            val cleanPhone = phoneNumber.trim().replace(" ", "").replace("-", "")
            val digits = cleanPhone.filter { it.isDigit() }
            val last10 = if (digits.length >= 10) digits.takeLast(10) else digits
            val connectId = cleanEmail.ifBlank { cleanPhone }.ifBlank { phoneOrHandle }.ifBlank { uid }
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
                "avatarSeed" to avatarSeed.take(128),
                "discoverability" to discoverabilityToMap(disc)
            )
            usersRef?.child(uid)?.setValue(profileMap)
        } catch (e: Exception) {
            Log.w(TAG, "Directory publish error: ${e.message}")
        }
    }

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
                    else -> serverErr ?: "Discovery backend unavailable (HTTP $code)."
                }
                throw IllegalStateException(message)
            }

            if (body.isBlank()) JSONObject() else JSONObject(body)
        }

    private suspend fun parseSanitizedDiscoveryResults(json: JSONObject, blockedIds: Set<String>): List<Contact> {
        val arr = json.optJSONArray("results") ?: return emptyList()
        val list = mutableListOf<Contact>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val uid = obj.optString("uid").trim()
            if (uid.isBlank() || uid == currentUserId || uid in blockedIds) continue
            val displayName = obj.optString("displayName").trim().ifBlank { "ZeroTrace User" }
            val username = obj.optString("username").trim().removePrefix("@")
            val avatarSeed = obj.optString("avatarSeed").trim().ifBlank { uid }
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
            val safeHandle = if (username.isNotBlank()) "@$username" else "ZeroTrace ID • ${uid.take(8)}"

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
     * Backend-enforced discovery search via Cloud Functions.
     * Never queries /users directly from client, never caches unapproved profiles,
     * and never returns phone numbers or email addresses in search results.
     */
    suspend fun searchUsersByEmailOrPhone(
        rawQuery: String,
        channel: DiscoverySearchChannel = DiscoverySearchChannel.AUTO
    ): List<Contact> {
        val query = rawQuery.trim()
        if (query.isBlank()) return emptyList()

        val payload = JSONObject()
            .put("query", query)
            .put("channel", channel.name)

        val response = postJsonToBackend("searchDiscoverableUsers", payload)
        val blockedIds = repository.getBlockedContactIds()
        val results = parseSanitizedDiscoveryResults(response, blockedIds)
        logUserActivity("USER_SEARCH", "Backend discovery (${channel.name}, ${results.size} match)")
        return results
    }

    /**
     * Batch contact-based discovery via Cloud Functions.
     * Respects recipient visibility, contactDiscoveryEnabled, and bidirectional blocks.
     */
    suspend fun discoverContactsFromAddressBook(identifiers: List<Pair<String, String>>): List<Contact> {
        if (identifiers.isEmpty()) return emptyList()
        val blockedIds = repository.getBlockedContactIds()
        val combined = LinkedHashMap<String, Contact>()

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
    }

    /**
     * Re-verifies a cached remote search result right before saving/connecting,
     * preventing stale cached search results from exposing newly hidden or blocked users.
     */
    suspend fun verifyTargetDiscoverable(
        targetUid: String,
        channel: DiscoverySearchChannel = DiscoverySearchChannel.USERNAME
    ): Boolean {
        if (targetUid.isBlank() || targetUid == currentUserId) return false
        if (targetUid in repository.getBlockedContactIds()) return false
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
        return discoverable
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
                            val senderId = snapshot.child("senderId").getValue(String::class.java) ?: "unknown"
                            val senderName = snapshot.child("senderName").getValue(String::class.java)
                            val senderHandle = snapshot.child("senderHandle").getValue(String::class.java)
                            val content = snapshot.child("content").getValue(String::class.java) ?: ""
                            val typeStr = snapshot.child("type").getValue(String::class.java) ?: "TEXT"
                            val timestamp = snapshot.child("timestamp").getValue(Long::class.java) ?: System.currentTimeMillis()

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

                            if (id in revokedMessageIds) {
                                snapshot.ref.removeValue()
                                return@launch
                            }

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
                                val statusItem = StatusItem(
                                    id = id,
                                    ownerId = senderId,
                                    ownerName = senderName?.takeIf { it.isNotBlank() } ?: senderHandle ?: "ZeroTrace User",
                                    ownerHandle = senderHandle.orEmpty(),
                                    ownerAvatarSeed = senderId,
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
                                conversationId = convId,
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
                                isDeviceOnly = true
                            )

                            // 1. Check if blocked before storing or notifying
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
                            if (senderId != currentUserId && senderId != "unknown") {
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
        if (isDemoContact(recipientId)) {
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
                    val senderHandle = currentUserEmail.ifBlank { currentUserPhone }
                        .ifBlank { currentUserHandle }
                        .ifBlank { sender.phoneOrHandle }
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
            val senderHandle = currentUserEmail.ifBlank { currentUserPhone }
                .ifBlank { currentUserHandle }
                .ifBlank { sender.phoneOrHandle }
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
                val senderHandle = currentUserEmail.ifBlank { currentUserPhone }
                    .ifBlank { currentUserHandle }
                    .ifBlank { sender.phoneOrHandle }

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
                val senderHandle = currentUserEmail.ifBlank { currentUserPhone }
                    .ifBlank { currentUserHandle }
                    .ifBlank { sender.phoneOrHandle }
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

    /**
     * Publishes a 24h status update exclusively to saved contacts via ephemeral Firebase transit.
     * Unsaved users never receive the status payload.
     */
    fun publishStatusToSavedContacts(status: StatusItem) {
        scope.launch {
            try {
                ensureDatabaseInitialized()
                val sender = repository.getCurrentUser()
                val senderId = currentUserId.ifBlank { sender.id }
                val senderHandle = currentUserEmail.ifBlank { currentUserPhone }
                    .ifBlank { currentUserHandle }
                    .ifBlank { sender.phoneOrHandle }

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
                val senderHandle = currentUserEmail.ifBlank { currentUserPhone }
                    .ifBlank { currentUserHandle }
                    .ifBlank { sender.phoneOrHandle }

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
                    val status = snapshot.child("status").getValue(String::class.java)
                    val ts = snapshot.child("timestamp").getValue(Long::class.java) ?: 0L
                    val isFresh = ts == 0L || (System.currentTimeMillis() - ts) < 120_000L
                    if (status == "RINGING" && isFresh) {
                        val callId = snapshot.key ?: return
                        val callerId = snapshot.child("callerId").getValue(String::class.java) ?: "Unknown"
                        val callerName = snapshot.child("callerName").getValue(String::class.java) ?: "Caller"
                        val callerHandle = snapshot.child("callerHandle").getValue(String::class.java) ?: ""
                        val callTypeStr = snapshot.child("callType").getValue(String::class.java) ?: "AUDIO"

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
