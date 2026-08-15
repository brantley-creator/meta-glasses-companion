package expo.modules.metawearables

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition
import expo.modules.kotlin.Promise
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.RegistrationState
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.core.types.DatResult
import com.meta.wearable.dat.camera.StreamSession
import com.meta.wearable.dat.camera.startStreamSession
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamSessionState
import com.meta.wearable.dat.camera.types.VideoQuality
import com.meta.wearable.dat.camera.types.VideoFrame
import com.meta.wearable.dat.camera.types.PhotoData
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class ExpoMetaWearablesModule : Module() {
    private var isInitialized = false
    private var streamSession: StreamSession? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var audioRecordThread: Thread? = null
    private var isAudioStreaming = false
    private var audioManager: AudioManager? = null
    private var bluetoothScoActive = false
    private var scoReceiver: BroadcastReceiver? = null
    private var currentAudioSource = "phone"
    private var echoCanceler: AcousticEchoCanceler? = null
    private var bluetoothHeadsetProxy: BluetoothHeadset? = null
    private var btHeadsetReceiver: BroadcastReceiver? = null
    private var isSdkInitialized = false
    private var isSdkRegistered = false

    companion object {
        private const val TAG = "ExpoMetaWearables"
    }

    override fun definition() = ModuleDefinition {
        Name("ExpoMetaWearables")

        Events(
            "onConnectionChange",
            "onStreamStateChange",
            "onVideoFrame",
            "onAudioChunk",
            "onAudioSourceChange"
        )

        OnDestroy {
            stopAudioStreamInternal()
            stopAudioPlaybackInternal()
            unregisterScoReceiver()
            unregisterBtHeadsetReceiver()
            disableBluetoothSco()
            cleanupBluetoothHeadsetProxy()
            streamSession?.close()
            streamSession = null
            scope.cancel()
        }

        AsyncFunction("initialize") { promise: Promise ->
            try {
                val context = appContext.reactContext ?: run {
                    promise.reject("ERR_NO_CONTEXT", "React context not available", null)
                    return@AsyncFunction
                }

                audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                isInitialized = true

                try {
                    Wearables.initialize(context.applicationContext)
                    isSdkInitialized = true

                    if (Wearables.registrationState.value is RegistrationState.Unavailable) {
                        Log.w(TAG, "SDK initialized but registration unavailable — check APP_ID/CLIENT_TOKEN in manifest")
                    }

                    setupRegistrationMonitoring()
                    setupDeviceMonitoring()
                    Log.d(TAG, "Meta SDK initialized successfully")
                } catch (sdkError: Exception) {
                    isSdkInitialized = false
                    Log.w(TAG, "Meta SDK failed to initialize: ${sdkError.message} — running in BT-only mode")
                }

                setupBluetoothHeadsetMonitoring(context)

                Log.d(TAG, "Module initialized (SDK=${isSdkInitialized}, BT monitoring active)")
                promise.resolve(null)
            } catch (e: Exception) {
                promise.reject("ERR_INIT", e.message ?: "Failed to initialize", e)
            }
        }

        AsyncFunction("isDeviceConnected") { promise: Promise ->
            if (!isInitialized) {
                promise.reject("ERR_NOT_INITIALIZED", "Module not initialized", null)
                return@AsyncFunction
            }
            try {
                if (isSdkInitialized) {
                    val state = Wearables.registrationState.value
                    if (state is RegistrationState.Registered) {
                        isSdkRegistered = true
                        promise.resolve(true)
                        return@AsyncFunction
                    }
                }

                val btConnected = isBluetoothHeadsetConnected()
                if (btConnected) {
                    Log.d(TAG, "BT headset detected — reporting connected (BT-only mode)")
                }
                promise.resolve(btConnected)
            } catch (e: Exception) {
                promise.resolve(false)
            }
        }

        AsyncFunction("getDeviceInfo") { promise: Promise ->
            if (!isInitialized) {
                promise.reject("ERR_NOT_INITIALIZED", "Module not initialized", null)
                return@AsyncFunction
            }
            try {
                if (isSdkInitialized) {
                    val state = Wearables.registrationState.value
                    if (state is RegistrationState.Registered) {
                        val devices = Wearables.devices.value
                        val info = mapOf(
                            "model" to "Meta Ray-Ban",
                            "isConnected" to true,
                            "sdkRegistered" to true,
                            "deviceCount" to devices.size
                        )
                        promise.resolve(info)
                        return@AsyncFunction
                    }
                }

                val btDeviceName = getBluetoothHeadsetDeviceName()
                if (btDeviceName != null) {
                    val info = mapOf(
                        "model" to btDeviceName,
                        "isConnected" to true,
                        "sdkRegistered" to false,
                        "deviceCount" to 1
                    )
                    promise.resolve(info)
                } else {
                    promise.resolve(null)
                }
            } catch (e: Exception) {
                promise.resolve(null)
            }
        }

        AsyncFunction("connectDevice") { promise: Promise ->
            if (!isInitialized) {
                promise.reject("ERR_NOT_INITIALIZED", "Module not initialized", null)
                return@AsyncFunction
            }
            if (!isSdkInitialized) {
                Log.w(TAG, "connectDevice: SDK not available, BT-only mode — manual pairing required via Android settings")
                promise.resolve(null)
                return@AsyncFunction
            }
            try {
                val activity = appContext.currentActivity
                if (activity != null) {
                    Wearables.startRegistration(activity)
                    promise.resolve(null)
                } else {
                    promise.reject("ERR_NO_ACTIVITY", "No activity available", null)
                }
            } catch (e: Exception) {
                promise.reject("ERR_CONNECT", e.message ?: "Failed to connect", e)
            }
        }

        AsyncFunction("disconnectDevice") { promise: Promise ->
            if (!isInitialized) {
                promise.reject("ERR_NOT_INITIALIZED", "Module not initialized", null)
                return@AsyncFunction
            }
            try {
                streamSession?.close()
                streamSession = null

                if (isSdkInitialized) {
                    val activity = appContext.currentActivity
                    if (activity != null) {
                        Wearables.startUnregistration(activity)
                    }
                }
                promise.resolve(null)
            } catch (e: Exception) {
                promise.reject("ERR_DISCONNECT", e.message ?: "Failed to disconnect", e)
            }
        }

        AsyncFunction("startVideoStream") { options: Map<String, Any?>, promise: Promise ->
            if (!isInitialized || !isSdkInitialized) {
                promise.reject("ERR_NOT_INITIALIZED", "Meta SDK not available — camera features require valid APP_ID/CLIENT_TOKEN", null)
                return@AsyncFunction
            }

            try {
                streamSession?.close()
                streamSession = null

                val context = appContext.reactContext?.applicationContext ?: run {
                    promise.reject("ERR_NO_CONTEXT", "No context available", null)
                    return@AsyncFunction
                }

                val qualityStr = (options["quality"] as? String) ?: "LOW"
                val quality = when (qualityStr.uppercase()) {
                    "HIGH" -> VideoQuality.HIGH
                    "MEDIUM" -> VideoQuality.MEDIUM
                    else -> VideoQuality.LOW
                }
                val frameRate = (options["frameRate"] as? Number)?.toInt() ?: 24

                val deviceSelector = AutoDeviceSelector()
                val config = StreamConfiguration(
                    videoQuality = quality,
                    frameRate = frameRate
                )

                val session = Wearables.startStreamSession(
                    context = context,
                    deviceSelector = deviceSelector,
                    streamConfiguration = config
                )
                streamSession = session

                scope.launch {
                    session.state.collectLatest { state ->
                        val stateStr = when (state) {
                            StreamSessionState.STOPPED -> "stopped"
                            StreamSessionState.STARTING -> "starting"
                            StreamSessionState.STARTED -> "started"
                            StreamSessionState.STREAMING -> "streaming"
                            StreamSessionState.STOPPING -> "stopping"
                            StreamSessionState.CLOSED -> "closed"
                        }
                        Log.d(TAG, "Stream state: $stateStr")
                        sendEvent("onStreamStateChange", mapOf("state" to stateStr))
                    }
                }

                scope.launch {
                    session.videoStream.collect { frame ->
                        try {
                            val base64 = convertFrameToBase64(frame)
                            if (base64 != null) {
                                sendEvent("onVideoFrame", mapOf(
                                    "data" to base64,
                                    "width" to frame.width,
                                    "height" to frame.height,
                                    "timestamp" to frame.presentationTimeUs
                                ))
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Frame conversion error: ${e.message}")
                        }
                    }
                }

                Log.d(TAG, "Video stream started with quality=$qualityStr, frameRate=$frameRate")
                promise.resolve(null)
            } catch (e: Exception) {
                promise.reject("ERR_START_STREAM", e.message ?: "Failed to start stream", e)
            }
        }

        AsyncFunction("stopVideoStream") { promise: Promise ->
            try {
                streamSession?.close()
                streamSession = null
                promise.resolve(null)
            } catch (e: Exception) {
                promise.reject("ERR_STOP_STREAM", e.message ?: "Failed to stop stream", e)
            }
        }

        AsyncFunction("capturePhoto") { options: Map<String, Any?>, promise: Promise ->
            if (!isInitialized || !isSdkInitialized) {
                promise.reject("ERR_NOT_INITIALIZED", "Meta SDK not available — camera features require valid APP_ID/CLIENT_TOKEN", null)
                return@AsyncFunction
            }

            scope.launch {
                try {
                    val session = streamSession
                    if (session == null) {
                        promise.reject("ERR_NO_SESSION", "No active stream session", null)
                        return@launch
                    }

                    val result = session.capturePhoto()
                    result.onSuccess { photoData ->
                        val photoResult = when (photoData) {
                            is PhotoData.Bitmap -> {
                                val stream = ByteArrayOutputStream()
                                photoData.bitmap.compress(
                                    Bitmap.CompressFormat.JPEG,
                                    (options["quality"] as? Number)?.toInt() ?: 90,
                                    stream
                                )
                                val base64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                                mapOf(
                                    "uri" to "data:image/jpeg;base64,$base64",
                                    "width" to photoData.bitmap.width,
                                    "height" to photoData.bitmap.height,
                                    "type" to "photo"
                                )
                            }
                            is PhotoData.HEIC -> {
                                val buffer = photoData.data
                                val bytes = ByteArray(buffer.remaining())
                                buffer.get(bytes)
                                val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                                mapOf(
                                    "uri" to "data:image/heic;base64,$base64",
                                    "type" to "photo"
                                )
                            }
                            else -> {
                                mapOf(
                                    "uri" to "",
                                    "type" to "photo"
                                )
                            }
                        }
                        promise.resolve(photoResult)
                    }
                    result.onFailure { error ->
                        promise.reject("ERR_PHOTO_CAPTURE", error.message ?: "Failed to capture photo", error)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Photo capture error: ${e.message}")
                    promise.reject("ERR_PHOTO_CAPTURE", e.message ?: "Failed to capture photo", e)
                }
            }
        }

        AsyncFunction("requestCameraPermission") { promise: Promise ->
            if (!isInitialized || !isSdkInitialized) {
                promise.resolve(false)
                return@AsyncFunction
            }
            scope.launch {
                try {
                    val result = Wearables.checkPermissionStatus(Permission.CAMERA)
                    val status = result.getOrNull()
                    val granted = status is PermissionStatus.Granted
                    Log.d(TAG, "Camera permission check: status=$status, granted=$granted")
                    promise.resolve(granted)
                } catch (e: Exception) {
                    Log.e(TAG, "Permission check failed: ${e.message}")
                    promise.resolve(false)
                }
            }
        }

        AsyncFunction("requestMicrophonePermission") { promise: Promise ->
            promise.resolve(true)
        }

        AsyncFunction("startAudioStream") { config: Map<String, Any?>, promise: Promise ->
            val context = appContext.reactContext ?: run {
                promise.reject("ERR_NO_CONTEXT", "React context not available", null)
                return@AsyncFunction
            }

            val hasRecordPermission = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!hasRecordPermission) {
                Log.e(TAG, "RECORD_AUDIO permission not granted — cannot start native audio stream")
                promise.reject("ERR_PERMISSION", "RECORD_AUDIO permission not granted. Request it before calling startAudioStream.", null)
                return@AsyncFunction
            }

            val sampleRate = (config["sampleRate"] as? Number)?.toInt() ?: 16000
            val channels = (config["channels"] as? Number)?.toInt() ?: 1
            val intervalMs = (config["intervalMs"] as? Number)?.toInt() ?: 100
            val useBluetooth = (config["useBluetooth"] as? Boolean) ?: false

            scope.launch(Dispatchers.IO) {
                try {
                    if (isAudioStreaming) {
                        stopAudioStreamInternal()
                    }

                    var actualAudioSource = MediaRecorder.AudioSource.DEFAULT
                    var actualSampleRate = sampleRate

                    if (useBluetooth) {
                        val hasBtPermission = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.BLUETOOTH_CONNECT
                        ) == PackageManager.PERMISSION_GRANTED

                        if (hasBtPermission) {
                            val scoConnected = enableBluetoothScoAndWait(context)
                            if (scoConnected) {
                                actualAudioSource = MediaRecorder.AudioSource.VOICE_COMMUNICATION
                                currentAudioSource = "glasses"
                                Log.d(TAG, "Bluetooth SCO connected — using VOICE_COMMUNICATION source (glasses mic)")
                            } else {
                                Log.w(TAG, "Bluetooth SCO failed to connect within timeout — falling back to phone mic")
                                disableBluetoothSco()
                                actualAudioSource = MediaRecorder.AudioSource.DEFAULT
                                actualSampleRate = 16000
                                currentAudioSource = "phone"
                            }
                        } else {
                            Log.w(TAG, "BLUETOOTH_CONNECT permission not granted — using phone mic")
                            actualAudioSource = MediaRecorder.AudioSource.DEFAULT
                            actualSampleRate = 16000
                            currentAudioSource = "phone"
                        }
                    } else {
                        actualAudioSource = MediaRecorder.AudioSource.DEFAULT
                        actualSampleRate = sampleRate
                        currentAudioSource = "phone"
                        Log.d(TAG, "Bluetooth not requested — using phone mic at ${actualSampleRate}Hz")
                    }

                    val outputSampleRate = if (currentAudioSource == "glasses") 16000 else actualSampleRate
                    sendEvent("onAudioSourceChange", mapOf("source" to currentAudioSource, "sampleRate" to outputSampleRate))

                    scope.launch(Dispatchers.Main) { registerScoMonitor(context) }

                    val channelConfig = if (channels == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
                    val bufferSize = AudioRecord.getMinBufferSize(actualSampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT)
                    val samplesPerChunk = actualSampleRate * intervalMs / 1000
                    val bytesPerChunk = samplesPerChunk * 2

                    Log.d(TAG, "Creating AudioRecord: source=$actualAudioSource, sampleRate=$actualSampleRate, channels=$channels, bufferSize=$bufferSize, bytesPerChunk=$bytesPerChunk")

                    audioRecord = AudioRecord(
                        actualAudioSource,
                        actualSampleRate,
                        channelConfig,
                        AudioFormat.ENCODING_PCM_16BIT,
                        maxOf(bufferSize, bytesPerChunk)
                    )

                    if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                        Log.e(TAG, "AudioRecord failed to initialize — state=${audioRecord?.state}, source=$actualAudioSource")
                        if (actualAudioSource == MediaRecorder.AudioSource.VOICE_COMMUNICATION) {
                            Log.w(TAG, "VOICE_COMMUNICATION source failed — retrying with DEFAULT source (phone mic)")
                            audioRecord?.release()
                            disableBluetoothSco()
                            actualAudioSource = MediaRecorder.AudioSource.DEFAULT
                            actualSampleRate = 16000
                            currentAudioSource = "phone"
                            sendEvent("onAudioSourceChange", mapOf("source" to currentAudioSource, "sampleRate" to actualSampleRate))
                            val fallbackBufSize = AudioRecord.getMinBufferSize(actualSampleRate, channelConfig, AudioFormat.ENCODING_PCM_16BIT)
                            val fallbackBytesPerChunk = actualSampleRate * intervalMs / 1000 * 2
                            audioRecord = AudioRecord(
                                actualAudioSource,
                                actualSampleRate,
                                channelConfig,
                                AudioFormat.ENCODING_PCM_16BIT,
                                maxOf(fallbackBufSize, fallbackBytesPerChunk)
                            )
                            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                                Log.e(TAG, "AudioRecord fallback also failed — state=${audioRecord?.state}")
                                promise.reject("ERR_AUDIO_INIT", "AudioRecord failed to initialize with both VOICE_COMMUNICATION and DEFAULT sources.", null)
                                audioRecord?.release()
                                audioRecord = null
                                return@launch
                            }
                        } else {
                            promise.reject("ERR_AUDIO_INIT", "AudioRecord failed to initialize (state=${audioRecord?.state}).", null)
                            audioRecord?.release()
                            audioRecord = null
                            return@launch
                        }
                    }

                    val finalBytesPerChunk = actualSampleRate * intervalMs / 1000 * 2

                    audioRecord?.startRecording()
                    isAudioStreaming = true

                    if (actualAudioSource == MediaRecorder.AudioSource.DEFAULT) {
                        try {
                            if (AcousticEchoCanceler.isAvailable()) {
                                val sessionId = audioRecord?.audioSessionId ?: -1
                                if (sessionId >= 0) {
                                    echoCanceler = AcousticEchoCanceler.create(sessionId)
                                    echoCanceler?.enabled = true
                                    Log.d(TAG, "AcousticEchoCanceler enabled for phone mic (sessionId=$sessionId)")
                                }
                            } else {
                                Log.d(TAG, "AcousticEchoCanceler not available on this device")
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to enable AcousticEchoCanceler: ${e.message}")
                        }
                    }

                    val needsUpsampling = currentAudioSource == "glasses" && actualSampleRate == 8000

                    audioRecordThread = Thread {
                        Log.d(TAG, "Audio recording thread started (source=$currentAudioSource, sampleRate=$actualSampleRate, upsampling=${needsUpsampling})")
                        val buffer = ByteArray(finalBytesPerChunk)
                        while (isAudioStreaming) {
                            val bytesRead = audioRecord?.read(buffer, 0, finalBytesPerChunk) ?: -1
                            if (bytesRead > 0) {
                                val data = if (needsUpsampling) {
                                    upsample8kTo16k(buffer, bytesRead)
                                } else {
                                    if (bytesRead == finalBytesPerChunk) buffer else buffer.copyOf(bytesRead)
                                }
                                val base64 = Base64.encodeToString(data, Base64.NO_WRAP)
                                sendEvent("onAudioChunk", mapOf("data" to base64))
                            }
                        }
                        Log.d(TAG, "Audio recording thread ended")
                    }
                    audioRecordThread?.start()

                    Log.d(TAG, "Audio stream started: source=$currentAudioSource, captureRate=$actualSampleRate, outputRate=$outputSampleRate, upsampling=$needsUpsampling, channels=$channels, intervalMs=$intervalMs, bluetooth=$useBluetooth")
                    promise.resolve(mapOf("source" to currentAudioSource, "sampleRate" to outputSampleRate))
                } catch (e: Exception) {
                    Log.e(TAG, "startAudioStream error: ${e.message}", e)
                    promise.reject("ERR_AUDIO_START", e.message ?: "Failed to start audio stream", e)
                }
            }
        }

        AsyncFunction("stopAudioStream") { promise: Promise ->
            try {
                stopAudioStreamInternal()
                promise.resolve(null)
            } catch (e: Exception) {
                promise.reject("ERR_AUDIO_STOP", e.message ?: "Failed to stop audio stream", e)
            }
        }

        AsyncFunction("playAudioChunk") { base64Data: String, promise: Promise ->
            try {
                val pcmData = Base64.decode(base64Data, Base64.NO_WRAP)

                if (audioTrack == null) {
                    val sampleRate = 16000
                    val bufferSize = AudioTrack.getMinBufferSize(
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    )
                    audioTrack = AudioTrack(
                        AudioManager.STREAM_VOICE_CALL,
                        sampleRate,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        maxOf(bufferSize, pcmData.size),
                        AudioTrack.MODE_STREAM
                    )
                    audioTrack?.play()
                }

                audioTrack?.write(pcmData, 0, pcmData.size)
                promise.resolve(null)
            } catch (e: Exception) {
                promise.reject("ERR_AUDIO_PLAY", e.message ?: "Failed to play audio", e)
            }
        }

        AsyncFunction("stopAudioPlayback") { promise: Promise ->
            try {
                stopAudioPlaybackInternal()
                promise.resolve(null)
            } catch (e: Exception) {
                promise.reject("ERR_AUDIO_STOP_PLAY", e.message ?: "Failed to stop playback", e)
            }
        }

        AsyncFunction("setAudioRoute") { useBluetooth: Boolean, promise: Promise ->
            try {
                if (useBluetooth) {
                    enableBluetoothSco()
                } else {
                    disableBluetoothSco()
                }
                promise.resolve(null)
            } catch (e: Exception) {
                promise.reject("ERR_AUDIO_ROUTE", e.message ?: "Failed to set audio route", e)
            }
        }

        AsyncFunction("isRecording") { promise: Promise ->
            promise.resolve(isAudioStreaming)
        }
    }

    private fun convertFrameToBase64(frame: VideoFrame): String? {
        val buffer = frame.buffer
        val byteArray = ByteArray(buffer.remaining())
        val pos = buffer.position()
        buffer.get(byteArray)
        buffer.position(pos)

        val nv21 = convertI420toNV21(byteArray, frame.width, frame.height)
        val yuvImage = YuvImage(nv21, ImageFormat.NV21, frame.width, frame.height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, frame.width, frame.height), 50, out)
        val jpegBytes = out.toByteArray()
        return Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
    }

    private fun convertI420toNV21(input: ByteArray, width: Int, height: Int): ByteArray {
        val output = ByteArray(input.size)
        val size = width * height
        val quarter = size / 4
        input.copyInto(output, 0, 0, size)
        for (n in 0 until quarter) {
            output[size + n * 2] = input[size + quarter + n]
            output[size + n * 2 + 1] = input[size + n]
        }
        return output
    }

    private fun stopAudioStreamInternal() {
        isAudioStreaming = false
        unregisterScoReceiver()
        try {
            audioRecordThread?.join(1000)
        } catch (_: Exception) {}
        audioRecordThread = null
        try {
            echoCanceler?.release()
        } catch (_: Exception) {}
        echoCanceler = null
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
        Log.d(TAG, "Audio stream stopped")
    }

    private fun stopAudioPlaybackInternal() {
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null
        Log.d(TAG, "Audio playback stopped")
    }

    private fun enableBluetoothScoAndWait(context: Context): Boolean {
        val am = audioManager ?: return false
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        am.isBluetoothScoOn = true
        am.startBluetoothSco()
        bluetoothScoActive = true
        Log.d(TAG, "Bluetooth SCO requested — waiting for connection...")

        val lock = Object()
        var connected = false
        val tempReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val state = intent?.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)
                Log.d(TAG, "SCO state during wait: $state")
                if (state == AudioManager.SCO_AUDIO_STATE_CONNECTED) {
                    connected = true
                    synchronized(lock) { lock.notifyAll() }
                } else if (state == AudioManager.SCO_AUDIO_STATE_ERROR) {
                    synchronized(lock) { lock.notifyAll() }
                }
            }
        }

        val filter = IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(tempReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(tempReceiver, filter)
        }

        if (am.isBluetoothScoOn) {
            val currentState = am.isBluetoothScoOn
            Log.d(TAG, "SCO isBluetoothScoOn=$currentState — checking if already connected")
        }

        synchronized(lock) {
            if (!connected) {
                try {
                    lock.wait(3000)
                } catch (_: InterruptedException) {}
            }
        }

        try {
            context.unregisterReceiver(tempReceiver)
        } catch (_: Exception) {}

        Log.d(TAG, "SCO wait complete: connected=$connected")
        return connected
    }

    private fun registerScoMonitor(context: Context) {
        unregisterScoReceiver()
        scoReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val state = intent?.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)
                when (state) {
                    AudioManager.SCO_AUDIO_STATE_CONNECTED -> {
                        Log.d(TAG, "SCO monitor: glasses audio connected")
                        if (currentAudioSource != "glasses" && isAudioStreaming) {
                            currentAudioSource = "glasses"
                            sendEvent("onAudioSourceChange", mapOf("source" to "glasses"))
                        }
                    }
                    AudioManager.SCO_AUDIO_STATE_DISCONNECTED -> {
                        Log.w(TAG, "SCO monitor: glasses audio disconnected")
                        if (currentAudioSource == "glasses" && isAudioStreaming) {
                            currentAudioSource = "phone"
                            sendEvent("onAudioSourceChange", mapOf("source" to "phone"))
                        }
                    }
                }
            }
        }
        val filter = IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(scoReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(scoReceiver, filter)
        }
        Log.d(TAG, "SCO monitor registered")
    }

    private fun unregisterScoReceiver() {
        scoReceiver?.let { receiver ->
            try {
                appContext.reactContext?.unregisterReceiver(receiver)
            } catch (_: Exception) {}
            scoReceiver = null
            Log.d(TAG, "SCO monitor unregistered")
        }
    }

    private fun enableBluetoothSco() {
        audioManager?.let { am ->
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            am.isBluetoothScoOn = true
            am.startBluetoothSco()
            bluetoothScoActive = true
            Log.d(TAG, "Bluetooth SCO enabled for glasses audio")
        }
    }

    private fun disableBluetoothSco() {
        if (!bluetoothScoActive) return
        audioManager?.let { am ->
            am.stopBluetoothSco()
            am.isBluetoothScoOn = false
            am.mode = AudioManager.MODE_NORMAL
            bluetoothScoActive = false
            Log.d(TAG, "Bluetooth SCO disabled")
        }
    }

    private fun setupRegistrationMonitoring() {
        scope.launch {
            try {
                Wearables.registrationState.collectLatest { state ->
                    val status = when (state) {
                        is RegistrationState.Registered -> {
                            isSdkRegistered = true
                            "connected"
                        }
                        is RegistrationState.Registering -> "connecting"
                        is RegistrationState.Unregistering -> "disconnecting"
                        is RegistrationState.Available -> "available"
                        is RegistrationState.Unavailable -> {
                            isSdkRegistered = false
                            "disconnected"
                        }
                    }
                    Log.d(TAG, "Registration state changed: $status")
                    sendEvent("onConnectionChange", mapOf(
                        "status" to status,
                        "device" to null
                    ))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Registration monitoring error: ${e.message}")
            }
        }
    }

    private fun setupDeviceMonitoring() {
        scope.launch {
            try {
                Wearables.devices.collectLatest { devices ->
                    val hasDevice = devices.isNotEmpty()
                    Log.d(TAG, "Devices updated: ${devices.size} device(s)")
                    sendEvent("onConnectionChange", mapOf(
                        "status" to if (hasDevice) "connected" else "disconnected",
                        "device" to if (hasDevice) mapOf(
                            "model" to "Meta Ray-Ban",
                            "isConnected" to true
                        ) else null
                    ))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Device monitoring error: ${e.message}")
            }
        }
    }

    private fun isBluetoothHeadsetConnected(): Boolean {
        try {
            val am = audioManager ?: return false
            if (am.isBluetoothScoAvailableOffCall) {
                Log.d(TAG, "BT SCO available off-call — headset likely connected")
            }

            val proxy = bluetoothHeadsetProxy
            if (proxy != null) {
                val hasBtPermission = ContextCompat.checkSelfPermission(
                    appContext.reactContext ?: return false,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED

                if (hasBtPermission) {
                    val devices = proxy.connectedDevices
                    if (devices.isNotEmpty()) {
                        Log.d(TAG, "BT headset connected: ${devices[0].name}")
                        return true
                    }
                } else {
                    Log.d(TAG, "BLUETOOTH_CONNECT permission not granted — cannot query headset profile")
                }
            }

            return am.isBluetoothScoAvailableOffCall
        } catch (e: Exception) {
            Log.w(TAG, "Error checking BT headset: ${e.message}")
            return false
        }
    }

    private fun getBluetoothHeadsetDeviceName(): String? {
        try {
            val proxy = bluetoothHeadsetProxy ?: return null
            val hasBtPermission = ContextCompat.checkSelfPermission(
                appContext.reactContext ?: return null,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED

            if (hasBtPermission) {
                val devices = proxy.connectedDevices
                if (devices.isNotEmpty()) {
                    return devices[0].name ?: "Bluetooth Headset"
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error getting BT device name: ${e.message}")
        }
        return null
    }

    private fun setupBluetoothHeadsetMonitoring(context: Context) {
        if (btHeadsetReceiver != null) return

        try {
            val adapter = BluetoothAdapter.getDefaultAdapter()
            if (adapter == null) {
                Log.d(TAG, "No BluetoothAdapter available")
                return
            }

            adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
                    if (profile == BluetoothProfile.HEADSET && proxy is BluetoothHeadset) {
                        bluetoothHeadsetProxy = proxy
                        Log.d(TAG, "BluetoothHeadset profile proxy connected")

                        if (!isSdkRegistered && isBluetoothHeadsetConnected()) {
                            Log.d(TAG, "BT headset already connected at init — emitting connected event")
                            sendEvent("onConnectionChange", mapOf(
                                "status" to "connected",
                                "device" to mapOf(
                                    "model" to (getBluetoothHeadsetDeviceName() ?: "Bluetooth Headset"),
                                    "isConnected" to true
                                )
                            ))
                        }
                    }
                }

                override fun onServiceDisconnected(profile: Int) {
                    if (profile == BluetoothProfile.HEADSET) {
                        bluetoothHeadsetProxy = null
                        Log.d(TAG, "BluetoothHeadset profile proxy disconnected")
                    }
                }
            }, BluetoothProfile.HEADSET)

            val filter = IntentFilter().apply {
                addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            }
            btHeadsetReceiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (intent?.action == BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED) {
                        val state = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                        val prevState = intent.getIntExtra(BluetoothProfile.EXTRA_PREVIOUS_STATE, BluetoothProfile.STATE_DISCONNECTED)

                        if (isSdkRegistered) return

                        when (state) {
                            BluetoothProfile.STATE_CONNECTED -> {
                                val deviceName = getBluetoothHeadsetDeviceName() ?: "Bluetooth Headset"
                                Log.d(TAG, "BT headset connected: $deviceName")
                                sendEvent("onConnectionChange", mapOf(
                                    "status" to "connected",
                                    "device" to mapOf(
                                        "model" to deviceName,
                                        "isConnected" to true
                                    )
                                ))
                            }
                            BluetoothProfile.STATE_DISCONNECTED -> {
                                Log.d(TAG, "BT headset disconnected")
                                sendEvent("onConnectionChange", mapOf(
                                    "status" to "disconnected",
                                    "device" to null
                                ))
                            }
                        }
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(btHeadsetReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(btHeadsetReceiver, filter)
            }
            Log.d(TAG, "BT headset monitoring registered")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to setup BT headset monitoring: ${e.message}")
        }
    }

    private fun unregisterBtHeadsetReceiver() {
        try {
            btHeadsetReceiver?.let {
                appContext.reactContext?.unregisterReceiver(it)
            }
        } catch (_: Exception) {}
        btHeadsetReceiver = null
    }

    private fun cleanupBluetoothHeadsetProxy() {
        try {
            bluetoothHeadsetProxy?.let { proxy ->
                BluetoothAdapter.getDefaultAdapter()?.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
            }
        } catch (_: Exception) {}
        bluetoothHeadsetProxy = null
    }

    private fun upsample8kTo16k(input: ByteArray, bytesRead: Int): ByteArray {
        val sampleCount = bytesRead / 2
        if (sampleCount < 2) return input.copyOf(bytesRead)

        val outputSampleCount = sampleCount * 2 - 1
        val output = ByteArray(outputSampleCount * 2)
        val inputBuf = ByteBuffer.wrap(input, 0, bytesRead).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val outputBuf = ByteBuffer.wrap(output).order(java.nio.ByteOrder.LITTLE_ENDIAN)

        var prevSample = inputBuf.getShort(0)
        outputBuf.putShort(prevSample)

        for (i in 1 until sampleCount) {
            val curSample = inputBuf.getShort(i * 2)
            val interpolated = ((prevSample.toInt() + curSample.toInt()) / 2).toShort()
            outputBuf.putShort(interpolated)
            outputBuf.putShort(curSample)
            prevSample = curSample
        }

        return output
    }
}
