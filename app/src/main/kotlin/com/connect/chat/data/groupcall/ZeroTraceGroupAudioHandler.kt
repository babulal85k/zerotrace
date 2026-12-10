package com.connect.chat.data.groupcall

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.connect.chat.data.local.models.GroupCallAudioRoute
import com.connect.chat.ui.common.PermissionUtils
import io.livekit.android.audio.AudioHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure Android-SDK [AudioHandler] implementation for ZeroTrace group calls.
 * Handles audio focus, communication mode, Bluetooth/wired headset detection,
 * and Speaker/Earpiece routing without referencing private transitive audio libraries.
 */
class ZeroTraceGroupAudioHandler(
    private val context: Context
) : AudioHandler {

    private val tag = "ZeroTraceGroupAudio"
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var previousMode: Int? = null
    private var previousSpeakerOn: Boolean? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var isStarted = false
    private var preferredRoute: GroupCallAudioRoute = GroupCallAudioRoute.SPEAKER

    private val _deviceState = MutableStateFlow(EngineAudioDeviceState())
    val deviceState: StateFlow<EngineAudioDeviceState> = _deviceState.asStateFlow()

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshAvailableAndApply()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshAvailableAndApply()
        }
    }

    @Synchronized
    override fun start() {
        val am = audioManager ?: return
        if (isStarted) {
            refreshAvailableAndApply()
            return
        }
        isStarted = true
        previousMode = am.mode
        @Suppress("DEPRECATION")
        previousSpeakerOn = am.isSpeakerphoneOn

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { }
            .build()
        audioFocusRequest = req
        runCatching { am.requestAudioFocus(req) }

        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isMicrophoneMute = false
        }.onFailure { Log.w(tag, "Audio mode setup warning: ${it.message}") }

        runCatching { am.registerAudioDeviceCallback(deviceCallback, mainHandler) }
        refreshAvailableAndApply()
    }

    @Synchronized
    fun selectRoute(route: GroupCallAudioRoute) {
        preferredRoute = route
        if (isStarted) {
            refreshAvailableAndApply()
        } else {
            _deviceState.value = _deviceState.value.copy(activeRoute = route)
        }
    }

    @Synchronized
    override fun stop() {
        val am = audioManager ?: return
        if (!isStarted) return
        isStarted = false

        runCatching { am.unregisterAudioDeviceCallback(deviceCallback) }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { am.clearCommunicationDevice() }
        } else {
            @Suppress("DEPRECATION")
            runCatching { am.stopBluetoothSco() }
            @Suppress("DEPRECATION")
            runCatching { am.isBluetoothScoOn = false }
        }

        audioFocusRequest?.let { req ->
            runCatching { am.abandonAudioFocusRequest(req) }
        }
        audioFocusRequest = null

        @Suppress("DEPRECATION")
        previousSpeakerOn?.let { prevSpk ->
            runCatching { am.isSpeakerphoneOn = prevSpk }
        }
        previousMode?.let { prevMode ->
            runCatching { am.mode = prevMode }
        }
        previousMode = null
        previousSpeakerOn = null
    }

    private fun refreshAvailableAndApply() {
        val am = audioManager ?: return
        val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val available = linkedSetOf<GroupCallAudioRoute>()

        val hasBluetooth = outputs.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        val hasWired = outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
        val hasEarpiece = outputs.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
        val hasSpeaker = outputs.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }

        if (hasBluetooth) available.add(GroupCallAudioRoute.BLUETOOTH)
        if (hasWired) available.add(GroupCallAudioRoute.WIRED_HEADSET)
        if (hasSpeaker || available.isEmpty()) available.add(GroupCallAudioRoute.SPEAKER)
        if (hasEarpiece) available.add(GroupCallAudioRoute.EARPIECE)

        val effectiveRoute = when {
            preferredRoute in available -> preferredRoute
            GroupCallAudioRoute.BLUETOOTH in available && PermissionUtils.hasBluetoothConnectPermission(context) ->
                GroupCallAudioRoute.BLUETOOTH
            GroupCallAudioRoute.WIRED_HEADSET in available -> GroupCallAudioRoute.WIRED_HEADSET
            GroupCallAudioRoute.SPEAKER in available -> GroupCallAudioRoute.SPEAKER
            else -> available.first()
        }

        applyAudioRoute(am, effectiveRoute)
        _deviceState.value = EngineAudioDeviceState(
            activeRoute = effectiveRoute,
            availableRoutes = available
        )
    }

    private fun applyAudioRoute(am: AudioManager, route: GroupCallAudioRoute) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val commDevices = am.availableCommunicationDevices
            val targetTypeList = when (route) {
                GroupCallAudioRoute.BLUETOOTH -> listOf(
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                )
                GroupCallAudioRoute.WIRED_HEADSET -> listOf(
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                )
                GroupCallAudioRoute.SPEAKER -> listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                GroupCallAudioRoute.EARPIECE -> listOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)
            }
            val match = commDevices.firstOrNull { it.type in targetTypeList }
            if (match != null) {
                runCatching { am.setCommunicationDevice(match) }
                return
            }
        }

        @Suppress("DEPRECATION")
        when (route) {
            GroupCallAudioRoute.BLUETOOTH -> {
                if (PermissionUtils.hasBluetoothConnectPermission(context)) {
                    runCatching {
                        am.isSpeakerphoneOn = false
                        am.startBluetoothSco()
                        am.isBluetoothScoOn = true
                    }
                }
            }
            GroupCallAudioRoute.WIRED_HEADSET,
            GroupCallAudioRoute.EARPIECE -> {
                runCatching {
                    am.isBluetoothScoOn = false
                    am.stopBluetoothSco()
                    am.isSpeakerphoneOn = false
                }
            }
            GroupCallAudioRoute.SPEAKER -> {
                runCatching {
                    am.isBluetoothScoOn = false
                    am.stopBluetoothSco()
                    am.isSpeakerphoneOn = true
                }
            }
        }
    }
}
