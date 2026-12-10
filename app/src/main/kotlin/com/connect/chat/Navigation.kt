package com.connect.chat

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.firebase.IncomingCallEvent
import com.connect.chat.data.local.PublicIdentityUtils
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.data.local.models.GroupCallType
import com.connect.chat.data.local.models.SystemFeature
import com.connect.chat.data.webrtc.CallState
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.ui.admin.SuperAdminScreen
import com.connect.chat.ui.auth.AuthScreen
import com.connect.chat.ui.bots.BotConfigScreen
import com.connect.chat.ui.bots.BotCreateScreen
import com.connect.chat.ui.bots.BotManagerScreen
import com.connect.chat.ui.business.BusinessAccountScreen
import com.connect.chat.ui.business.BusinessDiscoveryScreen
import com.connect.chat.ui.call.AudioCallScreen
import com.connect.chat.ui.call.CallPipView
import com.connect.chat.ui.call.FloatingCallBubble
import com.connect.chat.ui.call.VideoCallScreen
import com.connect.chat.ui.chat.ChatDetailScreen
import com.connect.chat.ui.groupcall.FloatingGroupCallPill
import com.connect.chat.ui.groupcall.GroupCallScreenRoute
import com.connect.chat.ui.groups.CreateGroupScreen
import com.connect.chat.ui.groups.GroupChatScreen
import com.connect.chat.ui.groups.GroupDetailsScreen
import com.connect.chat.ui.groups.GroupJoinPreviewScreen
import com.connect.chat.ui.common.AccountSuspendedScreen
import com.connect.chat.ui.common.AppLockGateScreen
import com.connect.chat.ui.common.IncomingCallDialog
import com.connect.chat.ui.common.IncomingGroupCallDialog
import com.connect.chat.ui.common.MaintenanceModeScreen
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.contacts.SavedContactsScreen
import com.connect.chat.ui.invite.InviteFriendsScreen
import com.connect.chat.ui.invite.InviteQrScannerScreen
import com.connect.chat.ui.invite.InviteQrScreen
import com.connect.chat.ui.invite.InviteRedeemPreviewSheet
import com.connect.chat.ui.invite.InviteStatusScreen
import com.connect.chat.ui.invite.ReferralCodeEntryDialog
import com.connect.chat.ui.main.MainScreen
import com.connect.chat.ui.privacy.DevicePrivacyInfoScreen
import com.connect.chat.ui.privacy.EncryptionInfoScreen
import com.connect.chat.ui.profile.ProfileScreen
import com.connect.chat.ui.search.GlobalSearchScreen
import com.connect.chat.ui.settings.AppearanceSettingsScreen
import com.connect.chat.ui.settings.BlockedContactsScreen
import com.connect.chat.ui.settings.StorageManagementScreen
import com.connect.chat.ui.subscription.ProSubscriptionGateScreen
import com.connect.chat.ui.subscription.ProUpgradeSheet
import com.connect.chat.ui.subscription.SubscriptionPlansScreen
import com.connect.chat.ui.subscription.SubscriptionStatusScreen
import com.connect.chat.ui.theme.LocalReduceMotion
import com.connect.chat.ui.theme.LocalThemeAnimations
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import kotlinx.coroutines.launch

@Composable
fun MainNavigation(
  isInPipMode: Boolean = false,
  onEnterCallPip: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val app = ConnectApp.instance
  val authState by app.authManager.authState.collectAsStateWithLifecycle()
  val isAppLocked by app.appLockManager.isAppLocked.collectAsStateWithLifecycle()
  val activeCall by app.callManager.currentCall.collectAsStateWithLifecycle()
  val remoteVideoTrack by app.callManager.remoteVideoTrackFlow.collectAsStateWithLifecycle()
  val localVideoTrack by app.callManager.localVideoTrackFlow.collectAsStateWithLifecycle()
  val contactAvatarPhotos by app.firebaseRelay.contactAvatarPhotos.collectAsStateWithLifecycle()
  val incomingCallEvent by app.firebaseRelay.incomingCall.collectAsStateWithLifecycle()
  val incomingGroupCallEvent by app.firebaseRelay.incomingGroupCall.collectAsStateWithLifecycle()
  val groupCallState by app.groupCallManager.uiState.collectAsStateWithLifecycle()
  val pendingNavTarget by app.pendingNavTarget.collectAsStateWithLifecycle()
  val userSubscription by app.firebaseRelay.currentUserSubscription.collectAsStateWithLifecycle()
  val verifiedEntitlements by app.entitlementService.entitlements.collectAsStateWithLifecycle()
  val userModeration by app.firebaseRelay.currentUserModeration.collectAsStateWithLifecycle()
  val systemConfig by app.firebaseRelay.systemConfig.collectAsStateWithLifecycle()
  val forcedDisconnectAt by app.firebaseRelay.forcedDisconnectEvent.collectAsStateWithLifecycle()
  val reduceMotion = LocalReduceMotion.current
  val tokens = LocalZeroTraceTokens.current
  val scope = rememberCoroutineScope()

  LaunchedEffect(forcedDisconnectAt) {
    if (forcedDisconnectAt != null) {
      app.firebaseRelay.consumeForcedDisconnectEvent()
      Toast.makeText(context, "Your session was disconnected by an administrator.", Toast.LENGTH_LONG).show()
      app.firebaseRelay.onUserSignedOut()
      app.inviteManager.onUserSignedOut()
      app.entitlementService.onUserSignedOut()
      app.playBillingManager.onUserSignedOut()
      app.adManager.onUserSignedOut()
      app.authManager.signOut()
    }
  }

  when (val currentAuth = authState) {
    AuthState.Loading -> {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = tokens.primaryAccent)
      }
    }
    AuthState.Unauthenticated -> {
      AuthScreen()
    }
    is AuthState.Authenticated -> {
      if (currentAuth.isSuperAdmin) {
        SuperAdminScreen(
          adminEmail = currentAuth.email.orEmpty(),
          adminName = currentAuth.displayName,
          adminUid = currentAuth.uid
        )
        return
      }

      if (systemConfig.maintenanceMode) {
        LaunchedEffect(Unit) {
          app.firebaseRelay.dismissIncomingCall()
          app.notificationManager.dismissIncomingCallAlert()
          if (app.callManager.currentCall.value != null &&
            app.callManager.currentCall.value?.callState != CallState.ENDED
          ) {
            app.callManager.endCall()
          }
          ConnectBackgroundService.stop(context)
        }
        MaintenanceModeScreen(
          config = systemConfig,
          onRefresh = { app.firebaseRelay.refreshCurrentUserControlState() },
          onSignOut = {
            app.firebaseRelay.onUserSignedOut()
            app.inviteManager.onUserSignedOut()
            app.entitlementService.onUserSignedOut()
            app.playBillingManager.onUserSignedOut()
            app.adManager.onUserSignedOut()
            app.authManager.signOut()
          }
        )
        return
      }

      if (userModeration.isSuspended) {
        LaunchedEffect(Unit) {
          ConnectBackgroundService.stop(context)
        }
        AccountSuspendedScreen(
          moderation = userModeration,
          onRefresh = { app.firebaseRelay.refreshCurrentUserControlState() },
          onSignOut = {
            app.firebaseRelay.onUserSignedOut()
            app.inviteManager.onUserSignedOut()
            app.entitlementService.onUserSignedOut()
            app.playBillingManager.onUserSignedOut()
            app.adManager.onUserSignedOut()
            app.authManager.signOut()
          }
        )
        return
      }

      if (systemConfig.requireProForApp && !verifiedEntitlements.isPaidEntitled() && !userSubscription.isProActive()) {
        val publicHandle = PublicIdentityUtils.resolvePublicHandle(
          phoneOrHandle = currentAuth.email ?: currentAuth.phoneNumber,
          email = currentAuth.email,
          phoneNumber = currentAuth.phoneNumber,
          internalUid = currentAuth.uid
        )
        ProSubscriptionGateScreen(
          userDisplayName = PublicIdentityUtils.resolvePublicDisplayName(currentAuth.displayName, internalUid = currentAuth.uid),
          userEmailOrHandle = publicHandle,
          subscription = userSubscription,
          onSignOut = {
            app.firebaseRelay.onUserSignedOut()
            app.inviteManager.onUserSignedOut()
            app.entitlementService.onUserSignedOut()
            app.playBillingManager.onUserSignedOut()
            app.adManager.onUserSignedOut()
            app.authManager.signOut()
          }
        )
        return
      }

      var hasRequestedNotifPerm by rememberSaveable { mutableStateOf(false) }
      val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
      ) { _ ->
        ConnectBackgroundService.start(context)
      }

      LaunchedEffect(Unit) {
        ConnectBackgroundService.start(context)
        if (!hasRequestedNotifPerm &&
          Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          !PermissionUtils.hasNotificationPermission(context)
        ) {
          hasRequestedNotifPerm = true
          notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
      }

      val hasLiveCall = (activeCall != null && activeCall?.callState != CallState.ENDED) || groupCallState.hasActiveCall
      LaunchedEffect(systemConfig.callsEnabled, systemConfig.videoCallsEnabled, activeCall?.callId, activeCall?.callType, groupCallState.hasActiveCall) {
        val current = activeCall
        if (current != null && current.callState != CallState.ENDED) {
          val blockedByCalls = !app.firebaseRelay.isFeatureEnabled(SystemFeature.CALLS)
          val blockedByVideo = current.callType == CallType.VIDEO && !app.firebaseRelay.isFeatureEnabled(SystemFeature.VIDEO_CALLS)
          if (blockedByCalls || blockedByVideo) {
            app.callManager.endCall()
            Toast.makeText(
              context,
              if (blockedByVideo && !blockedByCalls) "Video calling disabled by administrator." else "Calling disabled by administrator.",
              Toast.LENGTH_SHORT
            ).show()
          }
        }
        if (groupCallState.hasActiveCall && !app.firebaseRelay.isFeatureEnabled(SystemFeature.CALLS)) {
          app.groupCallManager.leaveCall()
          Toast.makeText(context, "Calling disabled by administrator.", Toast.LENGTH_SHORT).show()
        }
      }
      if (isAppLocked && !isInPipMode && !hasLiveCall) {
        val navTarget = pendingNavTarget
        if (navTarget !is NotificationNavTarget.AnswerIncomingCall &&
          navTarget !is NotificationNavTarget.OpenActiveCall &&
          navTarget !is NotificationNavTarget.AnswerGroupCall &&
          navTarget !is NotificationNavTarget.OpenGroupCall
        ) {
          AppLockGateScreen(
            appLockManager = app.appLockManager,
            onUnlocked = {}
          )
          return
        }
      }

      val backStack = rememberNavBackStack(Main)
      var pendingIncomingAccept by remember { mutableStateOf<IncomingCallEvent?>(null) }
      var pendingOutboundCall by remember { mutableStateOf<Pair<Contact, CallType>?>(null) }
      var permissionMissingMessage by remember { mutableStateOf<String?>(null) }
      var requestedMainTab by remember { mutableStateOf<Int?>(null) }
      var showSearchProSheet by remember { mutableStateOf(false) }
      val pendingDeepLinkInvite by app.inviteManager.pendingDeepLinkInvite.collectAsStateWithLifecycle()
      val showPostRegistrationReferralPrompt by app.inviteManager.showPostRegistrationReferralPrompt.collectAsStateWithLifecycle()
      var manualInvitePreviewInput by remember { mutableStateOf<String?>(null) }

      if (showSearchProSheet) {
        ProUpgradeSheet(
          subscription = userSubscription,
          featureName = "HD Video Calls",
          onDismiss = { showSearchProSheet = false }
        )
      }

      fun acceptCallWithPermissions(call: IncomingCallEvent) {
        if (app.groupCallManager.uiState.value.hasActiveCall || app.groupCallManager.uiState.value.isJoining) {
          Toast.makeText(context, "End your active group call before answering a 1:1 call.", Toast.LENGTH_SHORT).show()
          return
        }
        if (!app.callManager.acceptIncomingCall(call.callId, call.callerId, call.callerName, call.callType)) {
          Toast.makeText(context, "Unable to answer 1:1 call right now.", Toast.LENGTH_SHORT).show()
          return
        }
        app.notificationManager.dismissIncomingCallAlert()
        scope.launch {
          app.repository.ensureIncomingCallerContact(
            callerId = call.callerId,
            callerName = call.callerName,
            callerHandle = call.callerHandle,
            markSaved = true
          )
        }
        if (call.callType == CallType.VIDEO) {
          backStack.add(VideoCall(call.callerId, call.callerName))
        } else {
          backStack.add(AudioCall(call.callerId, call.callerName))
        }
      }

      fun launchOutboundCall(contact: Contact, callType: CallType) {
        if (app.groupCallManager.uiState.value.hasActiveCall || app.groupCallManager.uiState.value.isJoining) {
          Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
          return
        }
        scope.launch {
          app.repository.startOrGetConversation(contact.copy(isSaved = true))
          val seed = PublicIdentityUtils.opaqueAvatarSeed(contact.id, contact.avatarSeed)
          if (!app.callManager.startCall(contact.id, contact.name, seed, callType)) {
            Toast.makeText(context, "End your active group call before starting a 1:1 call.", Toast.LENGTH_SHORT).show()
            return@launch
          }
          if (callType == CallType.VIDEO) {
            backStack.add(VideoCall(contact.id, contact.name))
          } else {
            backStack.add(AudioCall(contact.id, contact.name))
          }
        }
      }

      val incomingCallPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
      ) { results ->
        val call = pendingIncomingAccept
        pendingIncomingAccept = null
        if (call != null) {
          if (results.values.all { it }) {
            acceptCallWithPermissions(call)
          } else {
            permissionMissingMessage = "Microphone and Camera permissions are required to answer calls."
          }
        }
      }

      val outboundCallPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
      ) { results ->
        val pending = pendingOutboundCall
        pendingOutboundCall = null
        if (pending != null) {
          if (results.values.all { it }) {
            launchOutboundCall(pending.first, pending.second)
          } else {
            permissionMissingMessage = "Microphone and Camera permissions are required for audio/video calls."
          }
        }
      }

      LaunchedEffect(pendingNavTarget) {
        val target = pendingNavTarget ?: return@LaunchedEffect
        when (target) {
          is NotificationNavTarget.OpenChat -> {
            backStack.add(ChatDetail(target.conversationId, target.contactId, target.contactName))
          }
          is NotificationNavTarget.OpenGroupChat -> {
            backStack.add(GroupChat(target.groupId, target.groupName))
          }
          is NotificationNavTarget.AnswerIncomingCall -> {
            val call = IncomingCallEvent(
              callId = target.callId,
              callerId = target.callerId,
              callerName = target.callerName,
              callType = target.callType,
              callerHandle = target.callerHandle
            )
            if (!app.firebaseRelay.isFeatureEnabled(SystemFeature.CALLS) ||
              (call.callType == CallType.VIDEO && !app.firebaseRelay.isFeatureEnabled(SystemFeature.VIDEO_CALLS))
            ) {
              app.notificationManager.dismissIncomingCallAlert()
              app.callManager.declineIncomingCall(call.callId)
              Toast.makeText(context, "Calling is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else {
              val granted = if (call.callType == CallType.VIDEO) {
                PermissionUtils.hasVideoCallPermissions(context)
              } else {
                PermissionUtils.hasMicPermission(context)
              }
              if (granted) {
                acceptCallWithPermissions(call)
              } else {
                pendingIncomingAccept = call
                val perms = if (call.callType == CallType.VIDEO) {
                  PermissionUtils.videoCallPermissions()
                } else {
                  PermissionUtils.audioCallPermissions()
                }
                incomingCallPermLauncher.launch(perms)
              }
            }
          }
          is NotificationNavTarget.OpenActiveCall -> {
            val dest = if (target.callType == CallType.VIDEO) {
              VideoCall(target.contactId, target.contactName)
            } else {
              AudioCall(target.contactId, target.contactName)
            }
            if (backStack.lastOrNull() != dest) {
              backStack.removeAll { it is AudioCall || it is VideoCall }
              backStack.add(dest)
            }
          }
          is NotificationNavTarget.AnswerGroupCall -> {
            app.notificationManager.dismissIncomingGroupCallAlert()
            if (!app.firebaseRelay.isFeatureEnabled(SystemFeature.CALLS)) {
              scope.launch { app.groupCallManager.declineIncomingCall(target.callId) }
              Toast.makeText(context, "Calling is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
            } else if (app.callManager.isCallActive()) {
              Toast.makeText(context, "End your current 1:1 call before joining a group call.", Toast.LENGTH_SHORT).show()
            } else {
              backStack.removeAll { it is GroupCallRoute }
              backStack.add(
                GroupCallRoute(
                  callId = target.callId,
                  groupId = target.groupId,
                  groupName = target.groupName,
                  callType = target.callType.name
                )
              )
            }
          }
          is NotificationNavTarget.OpenGroupCall -> {
            val dest = GroupCallRoute(
              callId = target.callId,
              groupId = target.groupId,
              groupName = target.groupName,
              callType = target.callType.name
            )
            if (backStack.lastOrNull() != dest) {
              backStack.removeAll { it is GroupCallRoute }
              backStack.add(dest)
            }
          }
        }
        app.consumePendingNavTarget()
      }

      if (permissionMissingMessage != null) {
        AlertDialog(
          onDismissRequest = { permissionMissingMessage = null },
          title = { Text("Permission Required") },
          text = { Text(permissionMissingMessage!!) },
          confirmButton = {
            Button(
              onClick = {
                permissionMissingMessage = null
                PermissionUtils.openAppSettings(context)
              },
              colors = ButtonDefaults.buttonColors(
                containerColor = tokens.primaryAccent,
                contentColor = tokens.onAccent
              )
            ) {
              Text("Open Settings")
            }
          },
          dismissButton = {
            TextButton(onClick = { permissionMissingMessage = null }) {
              Text("Cancel")
            }
          }
        )
      }

      incomingCallEvent?.takeIf {
        app.firebaseRelay.isFeatureEnabled(SystemFeature.CALLS) &&
          (it.callType != CallType.VIDEO || app.firebaseRelay.isFeatureEnabled(SystemFeature.VIDEO_CALLS))
      }?.let { call ->
        IncomingCallDialog(
          callEvent = call,
          onAccept = {
            val granted = if (call.callType == CallType.VIDEO) {
              PermissionUtils.hasVideoCallPermissions(context)
            } else {
              PermissionUtils.hasMicPermission(context)
            }
            if (granted) {
              acceptCallWithPermissions(call)
            } else {
              pendingIncomingAccept = call
              val perms = if (call.callType == CallType.VIDEO) {
                PermissionUtils.videoCallPermissions()
              } else {
                PermissionUtils.audioCallPermissions()
              }
              incomingCallPermLauncher.launch(perms)
            }
          },
          onDecline = {
            app.notificationManager.dismissIncomingCallAlert()
            app.callManager.declineIncomingCall(call.callId)
          }
        )
      }

      if (incomingCallEvent == null) {
        incomingGroupCallEvent?.takeIf {
          app.firebaseRelay.isFeatureEnabled(SystemFeature.CALLS) &&
            (it.callType != GroupCallType.VIDEO || app.firebaseRelay.isFeatureEnabled(SystemFeature.VIDEO_CALLS)) &&
            !groupCallState.hasActiveCall
        }?.let { signal ->
          IncomingGroupCallDialog(
            signal = signal,
            onAccept = {
              if (app.callManager.isCallActive()) {
                Toast.makeText(context, "End your current 1:1 call before joining a group call.", Toast.LENGTH_SHORT).show()
                return@IncomingGroupCallDialog
              }
              app.notificationManager.dismissIncomingGroupCallAlert()
              backStack.removeAll { it is GroupCallRoute }
              backStack.add(
                GroupCallRoute(
                  callId = signal.callId,
                  groupId = signal.groupId,
                  groupName = signal.groupName,
                  callType = signal.callType.name
                )
              )
            },
            onDecline = {
              app.notificationManager.dismissIncomingGroupCallAlert()
              scope.launch { app.groupCallManager.declineIncomingCall(signal.callId) }
            }
          )
        }
      }

      val themeAnimations = LocalThemeAnimations.current
      val navAnimEnabled = !reduceMotion && themeAnimations.navigationTransitionAnimated
      val enterMs = if (!navAnimEnabled) 0 else themeAnimations.navigationTransitionMs
      val exitMs = if (!navAnimEnabled) 0 else themeAnimations.navigationExitTransitionMs
      val m3Emphasized = remember { CubicBezierEasing(0.2f, 0f, 0f, 1f) }
      val currentCallSnapshot = activeCall?.takeIf { it.callState != CallState.ENDED }

      if (isInPipMode && currentCallSnapshot != null) {
        CallPipView(
          session = currentCallSnapshot,
          remoteVideoTrack = remoteVideoTrack,
          localVideoTrack = localVideoTrack,
          eglContext = app.callManager.eglBase.eglBaseContext,
          contactAvatarPhoto = contactAvatarPhotos[currentCallSnapshot.contactId]
        )
        return
      }

      Box(modifier = Modifier.fillMaxSize()) {
        NavDisplay(
          backStack = backStack,
          onBack = { backStack.removeLastOrNull() },
          transitionSpec = {
            (slideInHorizontally(tween(enterMs, easing = m3Emphasized)) { it / 6 } +
              fadeIn(tween(enterMs, easing = m3Emphasized))) togetherWith
              (slideOutHorizontally(tween(exitMs, easing = m3Emphasized)) { -it / 8 } +
                scaleOut(targetScale = 0.96f, animationSpec = tween(exitMs)) +
                fadeOut(tween(exitMs)))
          },
          popTransitionSpec = {
            (slideInHorizontally(tween(enterMs, easing = m3Emphasized)) { -it / 8 } +
              scaleIn(initialScale = 0.96f, animationSpec = tween(enterMs, easing = m3Emphasized)) +
              fadeIn(tween(enterMs, easing = m3Emphasized))) togetherWith
              (slideOutHorizontally(tween(exitMs, easing = m3Emphasized)) { it / 5 } +
                fadeOut(tween(exitMs)))
          },
          predictivePopTransitionSpec = {
            (slideInHorizontally(tween(enterMs, easing = m3Emphasized)) { -it / 8 } +
              scaleIn(initialScale = 0.96f, animationSpec = tween(enterMs, easing = m3Emphasized)) +
              fadeIn(tween(enterMs, easing = m3Emphasized))) togetherWith
              (slideOutHorizontally(tween(exitMs, easing = m3Emphasized)) { it / 5 } +
                fadeOut(tween(exitMs)))
          },
          entryProvider =
            entryProvider {
              entry<Main> {
                MainScreen(
                  onNavigate = { navKey -> backStack.add(navKey) },
                  requestedTab = requestedMainTab,
                  onRequestedTabConsumed = { requestedMainTab = null }
                )
              }
              entry<ChatDetail> { key ->
                ChatDetailScreen(
                  conversationId = key.conversationId,
                  contactId = key.contactId,
                  contactName = key.contactName,
                  onBackClick = { backStack.removeLastOrNull() },
                  onStartAudioCall = {
                    backStack.removeAll { it is AudioCall || it is VideoCall }
                    backStack.add(AudioCall(key.contactId, key.contactName))
                  },
                  onStartVideoCall = {
                    backStack.removeAll { it is AudioCall || it is VideoCall }
                    backStack.add(VideoCall(key.contactId, key.contactName))
                  }
                )
              }
              entry<VideoCall> { key ->
                if (!systemConfig.callsEnabled || !systemConfig.videoCallsEnabled) {
                  LaunchedEffect(Unit) {
                    Toast.makeText(context, "Video calling is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                    if (backStack.lastOrNull() is VideoCall) backStack.removeLastOrNull()
                  }
                } else {
                  VideoCallScreen(
                    contactId = key.contactId,
                    contactName = key.contactName,
                    onCallEnded = {
                      if (backStack.lastOrNull() is VideoCall) {
                        backStack.removeLastOrNull()
                      }
                    },
                    onMinimize = {
                      if (backStack.lastOrNull() is VideoCall) {
                        backStack.removeLastOrNull()
                      }
                    },
                    onEnterPip = onEnterCallPip,
                    isInPipMode = isInPipMode
                  )
                }
              }
              entry<AudioCall> { key ->
                if (!systemConfig.callsEnabled) {
                  LaunchedEffect(Unit) {
                    Toast.makeText(context, "Calling is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                    if (backStack.lastOrNull() is AudioCall) backStack.removeLastOrNull()
                  }
                } else {
                  AudioCallScreen(
                    contactId = key.contactId,
                    contactName = key.contactName,
                    onCallEnded = {
                      if (backStack.lastOrNull() is AudioCall) {
                        backStack.removeLastOrNull()
                      }
                    },
                    onMinimize = {
                      if (backStack.lastOrNull() is AudioCall) {
                        backStack.removeLastOrNull()
                      }
                    },
                    onEnterPip = onEnterCallPip,
                    isInPipMode = isInPipMode
                  )
                }
              }
            entry<DevicePrivacyInfo> {
              DevicePrivacyInfoScreen(
                onBackClick = { backStack.removeLastOrNull() },
                onOpenEncryptionInfo = { backStack.add(EncryptionInfo) }
              )
            }
            entry<EncryptionInfo> {
              EncryptionInfoScreen(
                onBackClick = { backStack.removeLastOrNull() }
              )
            }
            entry<GlobalSearch> {
              GlobalSearchScreen(
                onBackClick = { backStack.removeLastOrNull() },
                onOpenChat = { convId, contactId, contactName ->
                  backStack.add(ChatDetail(convId, contactId, contactName))
                },
                onStartCall = { contact, callType ->
                  if (!userModeration.canMakeCalls || !systemConfig.callsEnabled ||
                    (callType == CallType.VIDEO && !systemConfig.videoCallsEnabled)
                  ) {
                    Toast.makeText(context, "This call option is currently disabled.", Toast.LENGTH_LONG).show()
                  } else {
                    val granted = if (callType == CallType.VIDEO) {
                      PermissionUtils.hasVideoCallPermissions(context)
                    } else {
                      PermissionUtils.hasMicPermission(context)
                    }
                    if (granted) {
                      launchOutboundCall(contact, callType)
                    } else {
                      pendingOutboundCall = contact to callType
                      val perms = if (callType == CallType.VIDEO) {
                        PermissionUtils.videoCallPermissions()
                      } else {
                        PermissionUtils.audioCallPermissions()
                      }
                      outboundCallPermLauncher.launch(perms)
                    }
                  }
                }
              )
            }
            entry<Profile> {
              ProfileScreen(
                onBackClick = { backStack.removeLastOrNull() },
                onOpenPrivacyInfo = { backStack.add(DevicePrivacyInfo) },
                onOpenSettings = {
                  requestedMainTab = 5
                  backStack.removeLastOrNull()
                },
                onOpenInviteFriends = { backStack.add(InviteFriends) }
              )
            }
            entry<BlockedContacts> {
              BlockedContactsScreen(
                onBackClick = { backStack.removeLastOrNull() }
              )
            }
            entry<SavedContacts> {
              SavedContactsScreen(
                onBackClick = { backStack.removeLastOrNull() },
                onOpenChat = { convId, contactId, contactName ->
                  backStack.add(ChatDetail(convId, contactId, contactName))
                },
                onStartAudioCall = { contact ->
                  backStack.removeAll { it is AudioCall || it is VideoCall }
                  backStack.add(AudioCall(contact.id, contact.name))
                },
                onStartVideoCall = { contact ->
                  backStack.removeAll { it is AudioCall || it is VideoCall }
                  backStack.add(VideoCall(contact.id, contact.name))
                },
                onOpenInviteFriends = { backStack.add(InviteFriends) }
              )
            }
            entry<StorageManagement> {
              StorageManagementScreen(
                onBackClick = { backStack.removeLastOrNull() }
              )
            }
            entry<AppearanceSettings> {
              AppearanceSettingsScreen(
                onBackClick = { backStack.removeLastOrNull() }
              )
            }
            entry<InviteFriends> {
              if (!systemConfig.invitesEnabled) {
                LaunchedEffect(Unit) {
                  Toast.makeText(context, "Invites & referrals are currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                  if (backStack.lastOrNull() is InviteFriends) backStack.removeLastOrNull()
                }
              } else {
                InviteFriendsScreen(
                  onBackClick = { backStack.removeLastOrNull() },
                  onOpenQr = { inviteId -> backStack.add(InviteQr(inviteId)) },
                  onOpenStatus = { backStack.add(InviteStatusRoute) },
                  onOpenQrScanner = { backStack.add(InviteQrScanner) },
                  onPreviewInviteInput = { raw -> manualInvitePreviewInput = raw }
                )
              }
            }
            entry<InviteQr> { key ->
              if (!systemConfig.invitesEnabled) {
                LaunchedEffect(Unit) {
                  if (backStack.lastOrNull() is InviteQr) backStack.removeLastOrNull()
                }
              } else {
                InviteQrScreen(
                  inviteId = key.inviteId,
                  onBackClick = { backStack.removeLastOrNull() }
                )
              }
            }
            entry<InviteStatusRoute> {
              if (!systemConfig.invitesEnabled) {
                LaunchedEffect(Unit) {
                  if (backStack.lastOrNull() is InviteStatusRoute) backStack.removeLastOrNull()
                }
              } else {
                InviteStatusScreen(
                  onBackClick = { backStack.removeLastOrNull() },
                  onOpenQr = { inviteId -> backStack.add(InviteQr(inviteId)) }
                )
              }
            }
            entry<InviteQrScanner> {
              if (!systemConfig.invitesEnabled) {
                LaunchedEffect(Unit) {
                  if (backStack.lastOrNull() is InviteQrScanner) backStack.removeLastOrNull()
                }
              } else {
                InviteQrScannerScreen(
                  onBackClick = { backStack.removeLastOrNull() },
                  onInviteScanned = { payload ->
                    if (backStack.lastOrNull() is InviteQrScanner) {
                      backStack.removeLastOrNull()
                    }
                    manualInvitePreviewInput = payload
                  }
                )
              }
            }
            entry<SubscriptionPlans> {
              if (!systemConfig.subscriptionsMenuEnabled) {
                LaunchedEffect(Unit) {
                  Toast.makeText(context, "Subscriptions menu is currently disabled.", Toast.LENGTH_SHORT).show()
                  backStack.removeLastOrNull()
                }
              } else {
                SubscriptionPlansScreen(
                  onBackClick = { backStack.removeLastOrNull() },
                  onOpenStatus = { backStack.add(SubscriptionStatus) },
                  onOpenBusinessAccount = { backStack.add(BusinessAccount) }
                )
              }
            }
            entry<SubscriptionStatus> {
              if (!systemConfig.subscriptionsMenuEnabled) {
                LaunchedEffect(Unit) {
                  Toast.makeText(context, "Subscriptions menu is currently disabled.", Toast.LENGTH_SHORT).show()
                  backStack.removeLastOrNull()
                }
              } else {
                SubscriptionStatusScreen(
                  onBackClick = { backStack.removeLastOrNull() },
                  onOpenPlans = { backStack.add(SubscriptionPlans) }
                )
              }
            }
            entry<BusinessAccount> {
              if (!systemConfig.businessFeaturesEnabled) {
                LaunchedEffect(Unit) {
                  Toast.makeText(context, "Business features are currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                  if (backStack.lastOrNull() is BusinessAccount) backStack.removeLastOrNull()
                }
              } else {
                BusinessAccountScreen(
                  onBackClick = { backStack.removeLastOrNull() },
                  onOpenPlans = { backStack.add(SubscriptionPlans) }
                )
              }
            }
            entry<BusinessDiscovery> {
              if (!systemConfig.businessFeaturesEnabled) {
                LaunchedEffect(Unit) {
                  Toast.makeText(context, "Business directory is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                  if (backStack.lastOrNull() is BusinessDiscovery) backStack.removeLastOrNull()
                }
              } else {
                BusinessDiscoveryScreen(
                  onBackClick = { backStack.removeLastOrNull() }
                )
              }
            }
            entry<GroupChat> { key ->
              GroupChatScreen(
                groupId = key.groupId,
                initialGroupName = key.groupName,
                onBackClick = { backStack.removeLastOrNull() },
                onOpenDetails = { gId -> backStack.add(GroupDetails(gId)) },
                onStartGroupCall = { gId, gName, cType ->
                  if (app.callManager.isCallActive()) {
                    Toast.makeText(context, "End your current 1:1 call before starting a group call.", Toast.LENGTH_SHORT).show()
                  } else {
                    backStack.removeAll { it is GroupCallRoute }
                    backStack.add(GroupCallRoute(callId = "", groupId = gId, groupName = gName, callType = cType.name))
                  }
                },
                onJoinGroupCall = { cId, gId, gName, cType ->
                  if (app.callManager.isCallActive()) {
                    Toast.makeText(context, "End your current 1:1 call before joining a group call.", Toast.LENGTH_SHORT).show()
                  } else {
                    backStack.removeAll { it is GroupCallRoute }
                    backStack.add(GroupCallRoute(callId = cId, groupId = gId, groupName = gName, callType = cType.name))
                  }
                }
              )
            }
            entry<GroupCreate> {
              CreateGroupScreen(
                onBackClick = { backStack.removeLastOrNull() },
                onGroupCreated = { groupId, groupName ->
                  if (backStack.lastOrNull() is GroupCreate) {
                    backStack.removeLastOrNull()
                  }
                  backStack.add(GroupChat(groupId, groupName))
                }
              )
            }
            entry<GroupDetails> { key ->
              GroupDetailsScreen(
                groupId = key.groupId,
                onBackClick = { backStack.removeLastOrNull() },
                onGroupRemoved = {
                  backStack.removeAll { it is GroupDetails || (it is GroupChat && it.groupId == key.groupId) }
                },
                onOpenBotConfig = { botId -> backStack.add(BotConfig(botId)) },
                onStartGroupCall = { gId, gName, cType ->
                  if (app.callManager.isCallActive()) {
                    Toast.makeText(context, "End your current 1:1 call before starting a group call.", Toast.LENGTH_SHORT).show()
                  } else {
                    backStack.removeAll { it is GroupCallRoute }
                    backStack.add(GroupCallRoute(callId = "", groupId = gId, groupName = gName, callType = cType.name))
                  }
                },
                onJoinGroupCall = { cId, gId, gName, cType ->
                  if (app.callManager.isCallActive()) {
                    Toast.makeText(context, "End your current 1:1 call before joining a group call.", Toast.LENGTH_SHORT).show()
                  } else {
                    backStack.removeAll { it is GroupCallRoute }
                    backStack.add(GroupCallRoute(callId = cId, groupId = gId, groupName = gName, callType = cType.name))
                  }
                }
              )
            }
            entry<GroupCallRoute> { key ->
              if (!systemConfig.callsEnabled) {
                LaunchedEffect(Unit) {
                  Toast.makeText(context, "Calling is currently disabled by the administrator.", Toast.LENGTH_SHORT).show()
                  if (backStack.lastOrNull() is GroupCallRoute) backStack.removeLastOrNull()
                }
              } else if (app.callManager.isCallActive() && !groupCallState.hasActiveCall) {
                LaunchedEffect(Unit) {
                  Toast.makeText(context, "End your current 1:1 call before starting or joining a group call.", Toast.LENGTH_SHORT).show()
                  if (backStack.lastOrNull() is GroupCallRoute) backStack.removeLastOrNull()
                }
              } else {
                val parsedType = if (key.callType == GroupCallType.VIDEO.name) GroupCallType.VIDEO else GroupCallType.AUDIO
                GroupCallScreenRoute(
                  callId = key.callId,
                  groupId = key.groupId,
                  groupName = key.groupName,
                  callType = parsedType,
                  onExitCallScreen = {
                    if (backStack.lastOrNull() is GroupCallRoute) {
                      backStack.removeLastOrNull()
                    }
                  },
                  onOpenGroupChat = { gId, gName ->
                    backStack.add(GroupChat(gId, gName))
                  }
                )
              }
            }
            entry<GroupJoinPreview> { key ->
              GroupJoinPreviewScreen(
                tokenOrUrl = key.tokenOrUrl,
                onBackClick = { backStack.removeLastOrNull() },
                onJoinedGroup = { groupId, groupName ->
                  if (backStack.lastOrNull() is GroupJoinPreview) {
                    backStack.removeLastOrNull()
                  }
                  backStack.add(GroupChat(groupId, groupName))
                }
              )
            }
            entry<BotManager> {
              if (!currentAuth.isBotAdmin) {
                LaunchedEffect(Unit) {
                  Toast.makeText(context, "Bot Admin privileges required.", Toast.LENGTH_SHORT).show()
                  if (backStack.lastOrNull() is BotManager) backStack.removeLastOrNull()
                }
              } else {
                BotManagerScreen(
                  onBackClick = { backStack.removeLastOrNull() },
                  onCreateBot = { backStack.add(BotCreate) },
                  onOpenBotConfig = { botId -> backStack.add(BotConfig(botId)) }
                )
              }
            }
            entry<BotCreate> {
              if (!currentAuth.isBotAdmin) {
                LaunchedEffect(Unit) {
                  if (backStack.lastOrNull() is BotCreate) backStack.removeLastOrNull()
                }
              } else {
                BotCreateScreen(
                  onBackClick = { backStack.removeLastOrNull() },
                  onBotCreated = { botId ->
                    if (backStack.lastOrNull() is BotCreate) {
                      backStack.removeLastOrNull()
                    }
                    backStack.add(BotConfig(botId))
                  }
                )
              }
            }
            entry<BotConfig> { key ->
              if (!currentAuth.isBotAdmin) {
                LaunchedEffect(Unit) {
                  if (backStack.lastOrNull() is BotConfig) backStack.removeLastOrNull()
                }
              } else {
                BotConfigScreen(
                  botId = key.botId,
                  onBackClick = { backStack.removeLastOrNull() },
                  onBotDeleted = {
                    if (backStack.lastOrNull() is BotConfig) backStack.removeLastOrNull()
                  }
                )
              }
            }
          },
        )

        val activeInvitePreviewRaw = if (systemConfig.invitesEnabled) {
          manualInvitePreviewInput
            ?: pendingDeepLinkInvite?.let { parsed ->
              parsed.token.ifBlank { parsed.referralCode }
            }
        } else {
          null
        }

        if (!activeInvitePreviewRaw.isNullOrBlank()) {
          InviteRedeemPreviewSheet(
            rawInput = activeInvitePreviewRaw,
            accepterDisplayName = currentAuth.displayName,
            onDismiss = {
              manualInvitePreviewInput = null
              app.inviteManager.consumePendingDeepLinkInvite()
            },
            onConnectedOpenChat = { contact ->
              manualInvitePreviewInput = null
              app.inviteManager.consumePendingDeepLinkInvite()
              scope.launch {
                val convId = app.repository.startOrGetConversation(contact.copy(isSaved = true))
                backStack.add(ChatDetail(convId, contact.id, contact.name))
              }
            }
          )
        } else if (showPostRegistrationReferralPrompt && systemConfig.invitesEnabled) {
          ReferralCodeEntryDialog(
            title = "Have a Referral or Invite Code?",
            subtitle = "Welcome to ZeroTrace! If someone invited you, enter their referral code (ZT-XXXX-XXXX) or invite link to connect privately, or skip.",
            onDismiss = { app.inviteManager.dismissPostRegistrationReferralPrompt(currentAuth.uid) },
            onOpenScanner = {
              app.inviteManager.dismissPostRegistrationReferralPrompt(currentAuth.uid)
              backStack.add(InviteQrScanner)
            },
            onSubmit = { raw ->
              app.inviteManager.dismissPostRegistrationReferralPrompt(currentAuth.uid)
              manualInvitePreviewInput = raw
            }
          )
        }

        val topRoute = backStack.lastOrNull()
        if (currentCallSnapshot != null && topRoute !is AudioCall && topRoute !is VideoCall) {
          FloatingCallBubble(
            session = currentCallSnapshot,
            remoteVideoTrack = remoteVideoTrack,
            localVideoTrack = localVideoTrack,
            eglContext = app.callManager.eglBase.eglBaseContext,
            contactAvatarPhoto = contactAvatarPhotos[currentCallSnapshot.contactId],
            onExpandCall = {
              val dest = if (currentCallSnapshot.callType == CallType.VIDEO) {
                VideoCall(currentCallSnapshot.contactId, currentCallSnapshot.contactName)
              } else {
                AudioCall(currentCallSnapshot.contactId, currentCallSnapshot.contactName)
              }
              backStack.removeAll { it is AudioCall || it is VideoCall }
              backStack.add(dest)
            },
            onToggleMute = { app.callManager.toggleMute() },
            onEndCall = { app.callManager.endCall() }
          )
        } else if (groupCallState.hasActiveCall && topRoute !is GroupCallRoute) {
          val activeCallInfo = groupCallState.callInfo
          if (activeCallInfo != null) {
            FloatingGroupCallPill(
              state = groupCallState,
              onExpand = {
                backStack.removeAll { it is GroupCallRoute }
                backStack.add(
                  GroupCallRoute(
                    callId = activeCallInfo.callId,
                    groupId = activeCallInfo.groupId,
                    groupName = activeCallInfo.groupName,
                    callType = activeCallInfo.callType.name
                  )
                )
              },
              onToggleMute = { scope.launch { app.groupCallManager.toggleMute() } },
              onLeave = { scope.launch { app.groupCallManager.leaveCall() } }
            )
          }
        }
      }
    }
  }
}
