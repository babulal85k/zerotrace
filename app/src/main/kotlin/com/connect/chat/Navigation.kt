package com.connect.chat

import android.Manifest
import android.os.Build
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
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.local.models.Contact
import com.connect.chat.service.ConnectBackgroundService
import com.connect.chat.ui.admin.SuperAdminScreen
import com.connect.chat.ui.auth.AuthScreen
import com.connect.chat.ui.call.AudioCallScreen
import com.connect.chat.ui.call.VideoCallScreen
import com.connect.chat.ui.chat.ChatDetailScreen
import com.connect.chat.ui.common.AppLockGateScreen
import com.connect.chat.ui.common.IncomingCallDialog
import com.connect.chat.ui.common.PermissionUtils
import com.connect.chat.ui.main.MainScreen
import com.connect.chat.ui.privacy.DevicePrivacyInfoScreen
import com.connect.chat.ui.privacy.EncryptionInfoScreen
import com.connect.chat.ui.profile.ProfileScreen
import com.connect.chat.ui.search.GlobalSearchScreen
import com.connect.chat.ui.settings.BlockedContactsScreen
import com.connect.chat.ui.settings.StorageManagementScreen
import com.connect.chat.ui.theme.LocalReduceMotion
import com.connect.chat.ui.theme.LocalZeroTraceTokens
import kotlinx.coroutines.launch

@Composable
fun MainNavigation() {
  val context = LocalContext.current
  val app = ConnectApp.instance
  val authState by app.authManager.authState.collectAsStateWithLifecycle()
  val isAppLocked by app.appLockManager.isAppLocked.collectAsStateWithLifecycle()
  val incomingCallEvent by app.firebaseRelay.incomingCall.collectAsStateWithLifecycle()
  val pendingNavTarget by app.pendingNavTarget.collectAsStateWithLifecycle()
  val reduceMotion = LocalReduceMotion.current
  val tokens = LocalZeroTraceTokens.current
  val scope = rememberCoroutineScope()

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

      if (isAppLocked) {
        val navTarget = pendingNavTarget
        if (navTarget !is NotificationNavTarget.AnswerIncomingCall &&
          navTarget !is NotificationNavTarget.OpenActiveCall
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

      fun acceptCallWithPermissions(call: IncomingCallEvent) {
        app.notificationManager.dismissIncomingCallAlert()
        scope.launch {
          app.repository.ensureIncomingCallerContact(
            callerId = call.callerId,
            callerName = call.callerName,
            callerHandle = call.callerHandle,
            markSaved = true
          )
        }
        app.callManager.acceptIncomingCall(call.callId, call.callerId, call.callerName, call.callType)
        if (call.callType == CallType.VIDEO) {
          backStack.add(VideoCall(call.callerId, call.callerName))
        } else {
          backStack.add(AudioCall(call.callerId, call.callerName))
        }
      }

      fun launchOutboundCall(contact: Contact, callType: CallType) {
        scope.launch {
          app.repository.startOrGetConversation(contact.copy(isSaved = true))
          app.callManager.startCall(contact.id, contact.name, contact.id, callType)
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
          is NotificationNavTarget.AnswerIncomingCall -> {
            val call = IncomingCallEvent(
              callId = target.callId,
              callerId = target.callerId,
              callerName = target.callerName,
              callType = target.callType,
              callerHandle = target.callerHandle
            )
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
          is NotificationNavTarget.OpenActiveCall -> {
            val dest = if (target.callType == CallType.VIDEO) {
              VideoCall(target.contactId, target.contactName)
            } else {
              AudioCall(target.contactId, target.contactName)
            }
            if (backStack.lastOrNull() != dest) {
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

      incomingCallEvent?.let { call ->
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

      val enterMs = if (reduceMotion) 0 else 280
      val exitMs = if (reduceMotion) 0 else 190
      val m3Emphasized = remember { CubicBezierEasing(0.2f, 0f, 0f, 1f) }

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
                  backStack.add(AudioCall(key.contactId, key.contactName))
                },
                onStartVideoCall = {
                  backStack.add(VideoCall(key.contactId, key.contactName))
                }
              )
            }
            entry<VideoCall> { key ->
              VideoCallScreen(
                contactId = key.contactId,
                contactName = key.contactName,
                onCallEnded = { backStack.removeLastOrNull() }
              )
            }
            entry<AudioCall> { key ->
              AudioCallScreen(
                contactId = key.contactId,
                contactName = key.contactName,
                onCallEnded = { backStack.removeLastOrNull() }
              )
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
              )
            }
            entry<Profile> {
              ProfileScreen(
                onBackClick = { backStack.removeLastOrNull() },
                onOpenPrivacyInfo = { backStack.add(DevicePrivacyInfo) },
                onOpenSettings = {
                  requestedMainTab = 4
                  backStack.removeLastOrNull()
                }
              )
            }
            entry<BlockedContacts> {
              BlockedContactsScreen(
                onBackClick = { backStack.removeLastOrNull() }
              )
            }
            entry<StorageManagement> {
              StorageManagementScreen(
                onBackClick = { backStack.removeLastOrNull() }
              )
            }
          },
      )
    }
  }
}
