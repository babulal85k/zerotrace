package com.connect.chat.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.connect.chat.ConnectApp
import com.connect.chat.data.groupcall.GroupCallUiState
import com.connect.chat.ui.common.PermissionUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch

/**
 * Dedicated foreground service for active ZeroTrace LiveKit group calls.
 * Dynamically elevates foreground service types to microphone, camera, and/or mediaProjection
 * strictly for granted permissions and active media states.
 */
class GroupCallService : Service() {

    private val tag = "GroupCallService"
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    private data class ServiceRenderKey(
        val callId: String?,
        val isConnected: Boolean,
        val isReconnecting: Boolean,
        val isMuted: Boolean,
        val isCameraEnabled: Boolean,
        val isScreenSharing: Boolean,
        val participantCount: Int,
        val durationBucket: Int
    )

    override fun onCreate() {
        super.onCreate()
        observeGroupCallState()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !ConnectApp.isInitialized) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val app = ConnectApp.instance
        val state = app.groupCallManager.uiState.value
        if (!state.hasActiveCall || app.firebaseRelay.isBlockedBySystemDisable()) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        promoteForState(state)
        return START_NOT_STICKY
    }

    private fun observeGroupCallState() {
        if (!ConnectApp.isInitialized) {
            stopSelf()
            return
        }
        val app = ConnectApp.instance
        observerJob?.cancel()
        observerJob = serviceScope.launch {
            app.groupCallManager.uiState
                .distinctUntilChangedBy { state ->
                    ServiceRenderKey(
                        callId = state.callInfo?.callId,
                        isConnected = state.isConnected,
                        isReconnecting = state.isReconnecting,
                        isMuted = state.isLocalMuted,
                        isCameraEnabled = state.isLocalCameraEnabled,
                        isScreenSharing = state.isLocalScreenSharing,
                        participantCount = state.participants.size,
                        durationBucket = state.durationSeconds / 15
                    )
                }
                .collect { state ->
                    if (!state.hasActiveCall || app.firebaseRelay.isBlockedBySystemDisable()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        promoteForState(state)
                    }
                }
        }
    }

    private fun promoteForState(state: GroupCallUiState) {
        val app = ConnectApp.instance
        val notification = app.notificationManager.buildOngoingGroupCallNotification(state)
        var types = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (PermissionUtils.hasMicPermission(this)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (state.isLocalCameraEnabled && PermissionUtils.hasCameraPermission(this)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            if (state.isLocalScreenSharing) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    ConnectNotificationManager.ONGOING_GROUP_CALL_NOTIFICATION_ID,
                    notification,
                    types
                )
            } else {
                startForeground(
                    ConnectNotificationManager.ONGOING_GROUP_CALL_NOTIFICATION_ID,
                    notification
                )
            }
        } catch (t: Throwable) {
            Log.w(tag, "startForeground fallback due to: ${t.message}")
            runCatching {
                startForeground(
                    ConnectNotificationManager.ONGOING_GROUP_CALL_NOTIFICATION_ID,
                    notification
                )
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(tag, "GroupCallService timeout triggered for fgsType=$fgsType")
        if (ConnectApp.isInitialized) {
            serviceScope.launch {
                ConnectApp.instance.groupCallManager.leaveCall()
            }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        observerJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_START_OR_SYNC = "com.connect.chat.GROUP_CALL_SYNC"
        private const val ACTION_STOP = "com.connect.chat.GROUP_CALL_STOP"

        fun sync(context: Context, state: GroupCallUiState) {
            if (state.hasActiveCall) {
                val intent = Intent(context, GroupCallService::class.java).apply {
                    action = ACTION_START_OR_SYNC
                }
                try {
                    ContextCompat.startForegroundService(context, intent)
                } catch (t: Throwable) {
                    Log.w("GroupCallService", "Unable to start/sync GroupCallService: ${t.message}")
                }
            } else {
                stop(context)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, GroupCallService::class.java))
            } catch (_: Throwable) {}
        }
    }
}
