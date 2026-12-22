package com.dmusic.app.core.player

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class AudioOutputKind(val label: String) {
    Bluetooth("Bluetooth"),
    Wired("Kabel / USB"),
    Speaker("Speaker HP"),
}

data class AudioOutputDevice(
    val key: String = "speaker:builtin",
    val name: String = "Speaker HP",
    val kind: AudioOutputKind = AudioOutputKind.Speaker,
)

@Serializable
data class DeviceEqProfile(
    val deviceKey: String,
    val deviceName: String,
    val kindName: String = AudioOutputKind.Bluetooth.name,
    val enabled: Boolean = true,
    val presetName: String = "Flat",
    val bandsDb: List<Float> = List(10) { 0f },
)

/**
 * Automatic Per-Device Bluetooth / Audio Output EQ Profile Manager:
 * Uses Android's `AudioManager.registerAudioDeviceCallback` (ZERO Bluetooth runtime permissions needed!)
 * to detect TWS earbuds, car Bluetooth audio, wired headphones, and phone speaker changes in real time
 * and switch 10-Band EQ profiles seamlessly.
 */
class BluetoothEqManager(context: Context) {
    private val appCtx = context.applicationContext
    private val audioManager = appCtx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _activeDevice = MutableStateFlow(detectCurrentOutputDevice())
    val activeDevice: StateFlow<AudioOutputDevice> = _activeDevice.asStateFlow()

    @Volatile
    private var onDeviceChangedCallback: ((AudioOutputDevice) -> Unit)? = null

    fun setOnDeviceChanged(cb: (AudioOutputDevice) -> Unit) {
        onDeviceChangedCallback = cb
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshActiveDevice()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshActiveDevice()
        }
    }

    init {
        runCatching {
            audioManager?.registerAudioDeviceCallback(deviceCallback, mainHandler)
        }.onFailure { err ->
            runCatching { Log.w(TAG, "AudioDeviceCallback registration failed: ${err.message}") }
        }
    }

    fun refreshActiveDevice() {
        val prev = _activeDevice.value
        val cur = detectCurrentOutputDevice()
        if (prev.key != cur.key || prev.name != cur.name) {
            _activeDevice.value = cur
            runCatching { Log.i(TAG, "Audio output switched: ${prev.name} -> ${cur.name} (${cur.kind})") }
            onDeviceChangedCallback?.invoke(cur)
        }
    }

    private fun detectCurrentOutputDevice(): AudioOutputDevice {
        val outputs = runCatching {
            audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty().toList()
        }.getOrDefault(emptyList())

        // 1. Prefer Bluetooth A2DP / BLE Audio headsets & car stereos
        val btDevice = outputs.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (d.type == AudioDeviceInfo.TYPE_BLE_HEADSET || d.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        }
        if (btDevice != null) {
            val name = btDevice.productName?.toString()?.trim().orEmpty().ifBlank { "Perangkat Bluetooth" }
            return AudioOutputDevice(
                key = "bt:${name.lowercase()}",
                name = name,
                kind = AudioOutputKind.Bluetooth,
            )
        }

        // 2. Next prefer wired / USB headphones
        val wired = outputs.firstOrNull { d ->
            d.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                d.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                d.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        if (wired != null) {
            val name = wired.productName?.toString()?.trim().orEmpty().ifBlank { "Headset Kabel / USB" }
            return AudioOutputDevice(
                key = "wired:${name.lowercase()}",
                name = name,
                kind = AudioOutputKind.Wired,
            )
        }

        return AudioOutputDevice(
            key = "speaker:builtin",
            name = "Speaker HP",
            kind = AudioOutputKind.Speaker,
        )
    }

    fun parseProfiles(rawJson: String): Map<String, DeviceEqProfile> {
        if (rawJson.isBlank() || rawJson == "{}") return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, DeviceEqProfile>>(rawJson)
        }.getOrDefault(emptyMap())
    }

    fun serializeProfiles(profiles: Map<String, DeviceEqProfile>): String {
        return runCatching { json.encodeToString(profiles) }.getOrDefault("{}")
    }

    companion object {
        private const val TAG = "DMusicBtEq"
    }
}
