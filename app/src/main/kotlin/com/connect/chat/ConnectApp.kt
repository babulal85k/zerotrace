package com.connect.chat

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import com.connect.chat.data.billing.ProSubscriptionManager
import com.connect.chat.data.firebase.AuthManager
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.firebase.BotAdminBackendClient
import com.connect.chat.data.firebase.FirebaseRelayManager
import com.connect.chat.data.firebase.FirebaseTransitConfig
import com.connect.chat.data.firebase.GroupCallBackendClient
import com.connect.chat.data.groupcall.GroupCallEngine
import com.connect.chat.data.groupcall.GroupCallManager
import com.connect.chat.data.groupcall.LiveKitCallEngine
import com.connect.chat.data.invite.InviteManager
import com.connect.chat.data.local.AppLockManager
import com.connect.chat.data.local.ChatPreferences
import com.connect.chat.data.local.ConnectDatabase
import com.connect.chat.data.local.LocalChatRepository
import android.provider.Settings
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.Message
import com.connect.chat.data.preferences.ThemePreferences
import com.connect.chat.data.webrtc.CallState
import com.connect.chat.data.webrtc.WebRtcCallManager
import com.connect.chat.monetization.AppCheckInitializer
import com.connect.chat.monetization.ConsentAndAdManager
import com.connect.chat.monetization.EntitlementService
import com.connect.chat.monetization.MonetizationBackendClient
import com.connect.chat.monetization.PlayBillingManager
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.service.ConnectNotificationManager
import com.connect.chat.service.GroupCallService
import com.connect.chat.ui.theme.ThemeManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

sealed class NotificationNavTarget {
    data class OpenChat(
        val conversationId: String,
        val contactId: String,
        val contactName: String
    ) : NotificationNavTarget()

    data class OpenGroupChat(
        val groupId: String,
        val groupName: String
    ) : NotificationNavTarget()

    data class AnswerIncomingCall(
        val callId: String,
        val callerId: String,
        val callerName: String,
        val callerHandle: String,
        val callType: CallType
    ) : NotificationNavTarget()

    data class OpenActiveCall(
        val contactId: String,
        val contactName: String,
        val callType: CallType
    ) : NotificationNavTarget()

    data class AnswerGroupCall(
        val callId: String,
        val groupId: String,
        val groupName: String,
        val callType: GroupCallType
    ) : NotificationNavTarget()

    data class OpenGroupCall(
        val callId: String,
        val groupId: String,
        val groupName: String,
        val callType: GroupCallType
    ) : NotificationNavTarget()
}

class ConnectApp : Application() {

    lateinit var database: ConnectDatabase
        private set

    lateinit var repository: LocalChatRepository
        private set

    lateinit var appLockManager: AppLockManager
        private set

    lateinit var chatPreferences: ChatPreferences
        private set

    lateinit var themePreferences: ThemePreferences
        private set

    lateinit var themeManager: ThemeManager
        private set

    lateinit var notificationManager: ConnectNotificationManager
        private set

    lateinit var firebaseRelay: FirebaseRelayManager
        private set

    lateinit var authManager: AuthManager
        private set

    lateinit var callManager: WebRtcCallManager
        private set

    lateinit var proSubscriptionManager: ProSubscriptionManager
        private set

    lateinit var monetizationBackendClient: MonetizationBackendClient
        private set

    lateinit var botAdminBackendClient: BotAdminBackendClient
        private set

    lateinit var groupCallBackendClient: GroupCallBackendClient
        private set

    lateinit var groupCallEngine: GroupCallEngine
        private set

    lateinit var groupCallManager: GroupCallManager
        private set

    lateinit var entitlementService: EntitlementService
        private set

    lateinit var playBillingManager: PlayBillingManager
        private set

    lateinit var adManager: ConsentAndAdManager
        private set

    lateinit var inviteManager: InviteManager
        private set

    lateinit var smartReplyRepository: com.connect.chat.data.ai.SmartReplyRepository
        private set

    private val appScope = CoroutineScope(Dispatchers.IO)
    private val startedActivities = AtomicInteger(0)

    @Volatile
    var activeForegroundConversationId: String? = null

    private val _pendingNavTarget = MutableStateFlow<NotificationNavTarget?>(null)
    val pendingNavTarget = _pendingNavTarget.asStateFlow()

    val isAppInForeground: Boolean
        get() = startedActivities.get() > 0

    override fun onCreate() {
        super.onCreate()
        instance = this

        AppCheckInitializer.initialize(this)

        database = ConnectDatabase(this)
        repository = LocalChatRepository(database)
        appLockManager = AppLockManager(this)
        chatPreferences = ChatPreferences(this)
        themePreferences = ThemePreferences(this)
        val systemReducedMotion = runCatching {
            Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
        themeManager = ThemeManager(themePreferences, initialSystemReducedMotion = systemReducedMotion)
        notificationManager = ConnectNotificationManager(this)
        firebaseRelay = FirebaseRelayManager(this, repository)
        authManager = AuthManager(this, repository)
        callManager = WebRtcCallManager(
            context = this,
            repository = repository,
            relayManager = firebaseRelay,
            isGroupCallActiveProvider = {
                this::groupCallManager.isInitialized &&
                    (groupCallManager.uiState.value.hasActiveCall || groupCallManager.uiState.value.isJoining)
            }
        )
        proSubscriptionManager = ProSubscriptionManager(this, firebaseRelay)

        val smartReplyProvider = com.connect.chat.data.ai.FirebaseSmartReplyProvider(
            functionsBaseUrl = FirebaseTransitConfig().functionsBaseUrl
        )
        smartReplyRepository = com.connect.chat.data.ai.SmartReplyRepository(
            provider = smartReplyProvider,
            isAppDisabledProvider = { firebaseRelay.isBlockedBySystemDisable() },
            isFeatureEnabledProvider = { firebaseRelay.isFeatureEnabled(com.connect.chat.data.local.models.SystemFeature.SMART_REPLIES) },
            settingsProvider = { chatPreferences.smartReplySettings.value }
        )

        monetizationBackendClient = MonetizationBackendClient(
            functionsBaseUrl = FirebaseTransitConfig().functionsBaseUrl
        )
        botAdminBackendClient = BotAdminBackendClient(monetizationBackendClient)
        groupCallBackendClient = GroupCallBackendClient(monetizationBackendClient)
        groupCallEngine = LiveKitCallEngine(this)
        groupCallManager = GroupCallManager(
            backendClient = groupCallBackendClient,
            engine = groupCallEngine,
            repository = repository,
            botAdminBackendClient = botAdminBackendClient,
            currentUidProvider = {
                (authManager.authState.value as? AuthState.Authenticated)?.uid
                    ?: FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
            },
            isOneToOneCallActiveProvider = {
                val active = callManager.currentCall.value
                active != null && active.callState != CallState.ENDED
            },
            screenShareNotificationProvider = { _, _ ->
                val activeState = groupCallManager.uiState.value
                if (activeState.hasActiveCall) {
                    ConnectNotificationManager.ONGOING_GROUP_CALL_NOTIFICATION_ID to
                        notificationManager.buildOngoingGroupCallNotification(activeState)
                } else {
                    null
                }
            },
            onCallLifecycleChanged = { state ->
                GroupCallService.sync(this, state)
            }
        )
        entitlementService = EntitlementService(monetizationBackendClient)
        playBillingManager = PlayBillingManager(this, monetizationBackendClient, entitlementService)
        playBillingManager.initialize()
        adManager = ConsentAndAdManager(this, entitlementService, monetizationBackendClient)

        inviteManager = InviteManager(this, repository, chatPreferences)
        inviteManager.checkPlayInstallReferrerIfNeeded()

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var backgroundLockJob: kotlinx.coroutines.Job? = null

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {
                val count = startedActivities.incrementAndGet()
                if (count == 1) {
                    backgroundLockJob?.cancel()
                    backgroundLockJob = null
                }
            }
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {
                val count = startedActivities.decrementAndGet()
                if (count < 0) startedActivities.set(0)
                if (count == 0) {
                    backgroundLockJob?.cancel()
                    backgroundLockJob = appScope.launch {
                        kotlinx.coroutines.delay(10_000L)
                        val activeCall = callManager.currentCall.value
                        val hasActiveOneToOneCall = activeCall != null && activeCall.callState != CallState.ENDED
                        val hasActiveGroupCall = groupCallManager.uiState.value.hasActiveCall
                        if (startedActivities.get() == 0 && !hasActiveOneToOneCall && !hasActiveGroupCall) {
                            appLockManager.lockApp()
                        }
                    }
                }
            }
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })

        // Seed initial device data, init Firebase Relay, and attach Auth listener
        appScope.launch {
            repository.seedSampleData()
        }
        firebaseRelay.initialize()
        authManager.initialize { uid, name, phoneOrHandle, email, phoneNumber, statusMessage, avatarSeed, isSuperAdmin ->
            firebaseRelay.onUserAuthenticated(
                uid = uid,
                name = name,
                phoneOrHandle = phoneOrHandle,
                email = email,
                phoneNumber = phoneNumber,
                statusMessage = statusMessage,
                avatarSeed = avatarSeed,
                isSuperAdmin = isSuperAdmin
            )
            inviteManager.onUserAuthenticated(uid = uid, isSuperAdmin = isSuperAdmin)
            entitlementService.onUserAuthenticated(uid = uid, isSuperAdmin = isSuperAdmin)
            if (isSuperAdmin) {
                playBillingManager.onUserSignedOut()
                adManager.onUserSignedOut()
                ConnectBackgroundService.stop(this)
            } else {
                playBillingManager.onUserAuthenticated(uid = uid)
                adManager.onUserAuthenticated(uid = uid, isSuperAdmin = false)
                if (!firebaseRelay.isBlockedBySystemDisable()) {
                    ConnectBackgroundService.start(this)
                }
            }
        }
    }

    fun onIncomingMessageArrived(message: Message, senderName: String?, senderHandle: String?) {
        if (firebaseRelay.isBlockedBySystemDisable()) {
            return
        }
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isScreenOn = powerManager?.isInteractive ?: true
        val viewingSameChat = isAppInForeground && isScreenOn &&
            activeForegroundConversationId == message.conversationId

        if (viewingSameChat) {
            return
        }

        appScope.launch {
            val conv = repository.getConversation(message.conversationId)
            val contact = repository.getContact(message.senderId)
            if (conv?.isMuted == true || contact?.isBlocked == true) {
                return@launch
            }
            val wakeScreen = chatPreferences.wakeScreenOnMessage.value || !isScreenOn
            val showLockscreenPreview = chatPreferences.showLockscreenPreview.value
            notificationManager.showIncomingMessageNotification(
                message = message,
                senderName = senderName.orEmpty(),
                senderHandle = senderHandle,
                wakeScreen = wakeScreen,
                showLockscreenPreview = showLockscreenPreview
            )
        }
    }

    fun onIncomingGroupMessageArrived(
        groupId: String,
        groupName: String?,
        message: Message,
        senderName: String?
    ) {
        if (firebaseRelay.isBlockedBySystemDisable()) return
        val convId = if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isScreenOn = powerManager?.isInteractive ?: true
        val viewingSameGroup = isAppInForeground && isScreenOn &&
            activeForegroundConversationId == convId
        if (viewingSameGroup) return

        appScope.launch {
            val currentUser = repository.getCurrentUser()
            if (message.senderId == currentUser.id && message.senderType == "HUMAN") {
                return@launch
            }
            val groupDetails = repository.getLocalGroupDetails(groupId)
            val pref = groupDetails?.notificationPref
            if (pref == com.connect.chat.data.local.models.GroupNotificationPref.MUTED) {
                return@launch
            }
            if (pref == com.connect.chat.data.local.models.GroupNotificationPref.MENTIONS_ONLY) {
                val handle = currentUser.phoneOrHandle.trim().removePrefix("@").lowercase()
                val myName = currentUser.name.trim().lowercase()
                val bodyLower = message.content.lowercase()
                val mentioned = (handle.isNotBlank() && bodyLower.contains("@$handle")) ||
                    (myName.isNotBlank() && bodyLower.contains("@$myName")) ||
                    message.isAnnouncement
                if (!mentioned) return@launch
            }
            val wakeScreen = chatPreferences.wakeScreenOnMessage.value || !isScreenOn
            val showLockscreenPreview = chatPreferences.showLockscreenPreview.value
            notificationManager.showIncomingGroupMessageNotification(
                groupId = groupId,
                groupName = groupName?.takeIf { it.isNotBlank() } ?: groupDetails?.group?.name.orEmpty(),
                message = message,
                senderName = senderName.orEmpty(),
                wakeScreen = wakeScreen,
                showLockscreenPreview = showLockscreenPreview
            )
        }
    }

    fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ConnectNotificationManager.ACTION_OPEN_CHAT -> {
                val convId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONVERSATION_ID).orEmpty()
                val contactId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONTACT_ID).orEmpty()
                val contactName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CONTACT_NAME)
                    .orEmpty()
                    .ifBlank { "ZeroTrace User" }
                if (convId.isNotBlank() && contactId.isNotBlank()) {
                    notificationManager.cancelConversationNotification(convId)
                    _pendingNavTarget.value = NotificationNavTarget.OpenChat(convId, contactId, contactName)
                }
            }
            ConnectNotificationManager.ACTION_OPEN_GROUP_CHAT -> {
                val groupId = intent.getStringExtra(ConnectNotificationManager.EXTRA_GROUP_ID).orEmpty()
                val groupName = intent.getStringExtra(ConnectNotificationManager.EXTRA_GROUP_NAME)
                    .orEmpty()
                    .ifBlank { "ZeroTrace Group" }
                if (groupId.isNotBlank()) {
                    val convId = if (groupId.startsWith("grp_")) groupId else "grp_$groupId"
                    notificationManager.cancelConversationNotification(convId)
                    _pendingNavTarget.value = NotificationNavTarget.OpenGroupChat(groupId, groupName)
                }
            }
            ConnectNotificationManager.ACTION_ANSWER_CALL -> {
                val callId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_ID).orEmpty()
                val callerId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_ID).orEmpty()
                val callerName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_NAME)
                    .orEmpty()
                    .ifBlank { "ZeroTrace Caller" }
                val callerHandle = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_HANDLE).orEmpty()
                val callType = if (intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_TYPE) == CallType.VIDEO.name) {
                    CallType.VIDEO
                } else {
                    CallType.AUDIO
                }
                if (callId.isNotBlank() && callerId.isNotBlank()) {
                    notificationManager.dismissIncomingCallAlert()
                    _pendingNavTarget.value = NotificationNavTarget.AnswerIncomingCall(
                        callId = callId,
                        callerId = callerId,
                        callerName = callerName,
                        callerHandle = callerHandle,
                        callType = callType
                    )
                }
            }
            ConnectNotificationManager.ACTION_OPEN_ACTIVE_CALL -> {
                val contactId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_ID).orEmpty()
                val contactName = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALLER_NAME)
                    .orEmpty()
                    .ifBlank { "ZeroTrace Call" }
                val callType = if (intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_TYPE) == CallType.VIDEO.name) {
                    CallType.VIDEO
                } else {
                    CallType.AUDIO
                }
                if (contactId.isNotBlank()) {
                    _pendingNavTarget.value = NotificationNavTarget.OpenActiveCall(
                        contactId = contactId,
                        contactName = contactName,
                        callType = callType
                    )
                }
            }
            ConnectNotificationManager.ACTION_ANSWER_GROUP_CALL -> {
                val callId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_ID).orEmpty()
                val groupId = intent.getStringExtra(ConnectNotificationManager.EXTRA_GROUP_ID).orEmpty()
                val groupName = intent.getStringExtra(ConnectNotificationManager.EXTRA_GROUP_NAME)
                    .orEmpty()
                    .ifBlank { "ZeroTrace Group" }
                val callType = if (intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_TYPE) == GroupCallType.VIDEO.name) {
                    GroupCallType.VIDEO
                } else {
                    GroupCallType.AUDIO
                }
                if (callId.isNotBlank() && groupId.isNotBlank()) {
                    notificationManager.dismissIncomingGroupCallAlert()
                    _pendingNavTarget.value = NotificationNavTarget.AnswerGroupCall(
                        callId = callId,
                        groupId = groupId,
                        groupName = groupName,
                        callType = callType
                    )
                }
            }
            ConnectNotificationManager.ACTION_OPEN_ACTIVE_GROUP_CALL -> {
                val callId = intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_ID).orEmpty()
                val groupId = intent.getStringExtra(ConnectNotificationManager.EXTRA_GROUP_ID).orEmpty()
                val groupName = intent.getStringExtra(ConnectNotificationManager.EXTRA_GROUP_NAME)
                    .orEmpty()
                    .ifBlank { "ZeroTrace Group" }
                val callType = if (intent.getStringExtra(ConnectNotificationManager.EXTRA_CALL_TYPE) == GroupCallType.VIDEO.name) {
                    GroupCallType.VIDEO
                } else {
                    GroupCallType.AUDIO
                }
                if (groupId.isNotBlank()) {
                    _pendingNavTarget.value = NotificationNavTarget.OpenGroupCall(
                        callId = callId,
                        groupId = groupId,
                        groupName = groupName,
                        callType = callType
                    )
                }
            }
        }
    }

    fun consumePendingNavTarget() {
        _pendingNavTarget.value = null
    }

    companion object {
        lateinit var instance: ConnectApp
            private set

        val isInitialized: Boolean
            get() = ::instance.isInitialized
    }
}
