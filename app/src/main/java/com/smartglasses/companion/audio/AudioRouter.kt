package com.smartglasses.companion.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.smartglasses.companion.data.MicSource
import kotlinx.coroutines.delay

private const val TAG = "AudioRouter"

class AudioRouter(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var routedDevice: AudioDeviceInfo? = null

    fun currentSource(phoneMicDebug: Boolean): MicSource {
        if (phoneMicDebug) return MicSource.PhoneDebug
        val active = audioManager.communicationDevice
        return if (active != null && isSco(active) && isLikelyGlasses(active, requireNameMatch = false)) {
            MicSource.Glasses
        } else {
            MicSource.NotRouted
        }
    }

    fun glassesScoPresent(): Boolean = findGlassesSco() != null

    suspend fun routeForCapture(phoneMicDebug: Boolean): Result<MicSource> {
        if (phoneMicDebug) {
            clearRoute()
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            return Result.success(MicSource.PhoneDebug)
        }

        val glasses = findGlassesSco()
            ?: return Result.failure(IllegalStateException("Glasses microphone not routed."))

        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        val set = audioManager.setCommunicationDevice(glasses)
        if (!set) {
            Log.e(TAG, "setCommunicationDevice failed for ${glasses.productName}")
            clearRoute()
            return Result.failure(IllegalStateException("Glasses microphone not routed."))
        }

        repeat(20) {
            val active = audioManager.communicationDevice
            if (active != null && active.id == glasses.id) {
                routedDevice = glasses
                Log.d(TAG, "Routed communication device to ${glasses.productName} (${glasses.id})")
                return Result.success(MicSource.Glasses)
            }
            delay(150)
        }

        Log.e(TAG, "Timed out waiting for glasses SCO route")
        clearRoute()
        return Result.failure(IllegalStateException("Glasses microphone not routed."))
    }

    fun clearRoute() {
        routedDevice = null
        try {
            audioManager.clearCommunicationDevice()
        } catch (e: Exception) {
            Log.w(TAG, "clearCommunicationDevice: ${e.message}")
        }
        audioManager.mode = AudioManager.MODE_NORMAL
    }

    fun registerDeviceCallback(onChange: () -> Unit): AudioDeviceCallback {
        val callback =
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    onChange()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    onChange()
                }
            }
        audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        return callback
    }

    fun unregisterDeviceCallback(callback: AudioDeviceCallback) {
        audioManager.unregisterAudioDeviceCallback(callback)
    }

    private fun findGlassesSco(): AudioDeviceInfo? {
        val scoDevices =
            try {
                (audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) +
                    audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS))
                    .filter { isSco(it) }
                    .distinctBy { it.id }
            } catch (e: SecurityException) {
                Log.w(TAG, "Bluetooth permission missing while listing SCO devices")
                return null
            }

        if (scoDevices.isEmpty()) {
            Log.w(TAG, "No Bluetooth SCO devices available")
            return null
        }

        val named = scoDevices.filter { isLikelyGlasses(it, requireNameMatch = true) }
        if (named.isNotEmpty()) {
            return named.first()
        }

        return if (scoDevices.size == 1) {
            Log.d(TAG, "Using the only SCO device: ${scoDevices.first().productName}")
            scoDevices.first()
        } else {
            Log.w(
                TAG,
                "Multiple SCO devices and none look like Meta glasses: " +
                    scoDevices.joinToString { it.productName?.toString().orEmpty() },
            )
            null
        }
    }

    private fun isSco(device: AudioDeviceInfo): Boolean =
        device.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO

    private fun isLikelyGlasses(device: AudioDeviceInfo, requireNameMatch: Boolean): Boolean {
        val name = device.productName?.toString()?.lowercase().orEmpty()
        if (name.isBlank()) return !requireNameMatch && isSco(device)
        val match =
            GLASSES_NAME_HINTS.any { hint -> name.contains(hint) }
        return if (requireNameMatch) match else isSco(device)
    }

    companion object {
        private val GLASSES_NAME_HINTS =
            listOf("meta", "ray-ban", "rayban", "oakley", "glasses", "hstn", "vanguard")
    }
}
