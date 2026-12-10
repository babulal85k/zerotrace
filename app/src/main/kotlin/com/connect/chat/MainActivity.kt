package com.connect.chat

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.connect.chat.data.firebase.AuthState
import com.connect.chat.data.local.ThemeModeOption
import com.connect.chat.data.local.models.CallType
import com.connect.chat.data.webrtc.CallSession
import com.connect.chat.data.webrtc.CallState
import com.connect.chat.service.ConnectNotificationManager
import com.connect.chat.service.NotificationActionReceiver
import com.connect.chat.ui.theme.ConnectTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  private val isInPipModeFlow = MutableStateFlow(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
    )
    ConnectApp.instance.handleNotificationIntent(intent)
    ConnectApp.instance.inviteManager.handleIncomingIntent(intent)

    lifecycleScope.launch {
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        ConnectApp.instance.callManager.currentCall
          .distinctUntilChangedBy { session ->
            val active = session?.takeIf { it.callState != CallState.ENDED }
            Triple(active?.callId, active?.callType, active?.isMuted)
          }
          .collect { session ->
            val active = session?.takeIf { it.callState != CallState.ENDED }
            updateCallLockscreenWindowFlags(
              hasActiveCall = active != null,
              keepScreenOn = active?.callType == CallType.VIDEO
            )
            updatePipParams(active)
          }
      }
    }

    lifecycleScope.launch {
      var lastConsentUid: String? = null
      repeatOnLifecycle(Lifecycle.State.STARTED) {
        ConnectApp.instance.authManager.authState.collect { state ->
          if (state is AuthState.Authenticated && !state.isSuperAdmin && lastConsentUid != state.uid) {
            lastConsentUid = state.uid
            ConnectApp.instance.adManager.requestUmpConsentIfNeeded(this@MainActivity)
          } else if (state !is AuthState.Authenticated) {
            lastConsentUid = null
          }
        }
      }
    }

    setContent {
      val app = ConnectApp.instance
      val themeConfig by app.themeManager.themeConfig.collectAsStateWithLifecycle()
      val wallpaper by app.chatPreferences.chatWallpaper.collectAsStateWithLifecycle()
      val isInPipMode by isInPipModeFlow.collectAsStateWithLifecycle()

      val systemDark = isSystemInDarkTheme()
      val useDark = when (themeConfig.customization.themeMode) {
        ThemeModeOption.DARK -> true
        ThemeModeOption.LIGHT -> false
        ThemeModeOption.SYSTEM -> systemDark
      }

      LaunchedEffect(useDark) {
        val barStyle = if (useDark) {
          SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
          SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(
          statusBarStyle = barStyle,
          navigationBarStyle = barStyle
        )
      }

      ConnectTheme(
        themeConfig = themeConfig,
        darkTheme = useDark,
        wallpaperOption = wallpaper
      ) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background
        ) {
          MainNavigation(
            isInPipMode = isInPipMode,
            onEnterCallPip = { enterCallPictureInPicture(forceIfAudio = true) }
          )
        }
      }
    }
  }

  override fun onResume() {
    super.onResume()
    val reduced = runCatching {
      android.provider.Settings.Global.getFloat(
        contentResolver,
        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
      ) == 0f
    }.getOrDefault(false)
    ConnectApp.instance.themeManager.updateSystemReducedMotion(reduced)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    ConnectApp.instance.handleNotificationIntent(intent)
    ConnectApp.instance.inviteManager.handleIncomingIntent(intent)
  }

  override fun onUserLeaveHint() {
    super.onUserLeaveHint()
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
      val active = ConnectApp.instance.callManager.currentCall.value
        ?.takeIf { it.callState != CallState.ENDED }
      if (active != null && active.callType == CallType.VIDEO) {
        enterCallPictureInPicture(forceIfAudio = false)
      }
    }
  }

  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    isInPipModeFlow.value = isInPictureInPictureMode
  }

  private fun supportsPip(): Boolean {
    return runCatching {
      packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }.getOrDefault(false)
  }

  private fun buildCallPipParams(session: CallSession?): PictureInPictureParams {
    val builder = PictureInPictureParams.Builder()
    val aspect = if (session?.callType == CallType.AUDIO) Rational(16, 10) else Rational(9, 16)
    builder.setAspectRatio(aspect)

    if (session != null && session.callState != CallState.ENDED) {
      val muteIntent = Intent(this, NotificationActionReceiver::class.java).apply {
        action = ConnectNotificationManager.ACTION_TOGGLE_MUTE_CALL
      }
      val mutePendingIntent = PendingIntent.getBroadcast(
        this,
        301,
        muteIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
      val muteLabel = if (session.isMuted) "Unmute" else "Mute"
      val muteIcon = Icon.createWithResource(
        this,
        if (session.isMuted) R.drawable.ic_call_mic else R.drawable.ic_call_mic_off
      )
      val muteAction = RemoteAction(muteIcon, muteLabel, muteLabel, mutePendingIntent)

      val hangupIntent = Intent(this, NotificationActionReceiver::class.java).apply {
        action = ConnectNotificationManager.ACTION_HANGUP_CALL
      }
      val hangupPendingIntent = PendingIntent.getBroadcast(
        this,
        302,
        hangupIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
      )
      val hangupIcon = Icon.createWithResource(this, R.drawable.ic_call_end)
      val hangupAction = RemoteAction(hangupIcon, "End Call", "End Call", hangupPendingIntent)

      builder.setActions(listOf(muteAction, hangupAction))
    } else {
      builder.setActions(emptyList())
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val autoEnter = session != null &&
        session.callState != CallState.ENDED &&
        session.callType == CallType.VIDEO
      builder.setAutoEnterEnabled(autoEnter)
      builder.setSeamlessResizeEnabled(true)
    }

    return builder.build()
  }

  private fun updatePipParams(session: CallSession?) {
    if (!supportsPip()) return
    runCatching {
      setPictureInPictureParams(buildCallPipParams(session))
    }
  }

  fun enterCallPictureInPicture(forceIfAudio: Boolean = false) {
    if (!supportsPip()) return
    val session = ConnectApp.instance.callManager.currentCall.value
      ?.takeIf { it.callState != CallState.ENDED } ?: return
    if (session.callType == CallType.AUDIO && !forceIfAudio) return
    runCatching {
      enterPictureInPictureMode(buildCallPipParams(session))
    }
  }

  @Suppress("DEPRECATION")
  private fun updateCallLockscreenWindowFlags(hasActiveCall: Boolean, keepScreenOn: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
      setShowWhenLocked(hasActiveCall)
      setTurnScreenOn(hasActiveCall)
    } else {
      if (hasActiveCall) {
        window.addFlags(
          WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
      } else {
        window.clearFlags(
          WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )
      }
    }
    if (keepScreenOn) {
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    } else {
      window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
  }
}
