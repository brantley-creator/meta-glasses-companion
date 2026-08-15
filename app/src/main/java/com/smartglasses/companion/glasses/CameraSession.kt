package com.smartglasses.companion.glasses

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.util.Base64
import android.util.Log
import com.meta.wearable.dat.camera.Camera
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.types.PhotoData
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamState
import com.meta.wearable.dat.camera.types.VideoFrame
import com.meta.wearable.dat.camera.types.VideoQuality
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "CameraSession"

class CameraSession(private val appContext: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: DeviceSession? = null
    private var camera: Camera? = null
    private var stateJob: Job? = null
    private var errorJob: Job? = null
    private var streamStateJob: Job? = null
    private var streamErrorJob: Job? = null
    private var frameJob: Job? = null

    private val sessionState = MutableStateFlow<DeviceSessionState?>(null)
    private val _streaming = MutableStateFlow(false)
    val streaming: StateFlow<Boolean> = _streaming

    private var videoListener: ((String, Int) -> Unit)? = null
    private var frameIndex = 0
    private var paused = false

    val isStreaming: Boolean
        get() = _streaming.value

    fun warmup() {
        if (!WearablesInit.initialized) {
            WearablesInit.initialize(appContext)
        }
    }

    suspend fun captureJpeg(): ByteArray? {
        if (!WearablesInit.cameraPermissionGranted()) {
            Log.w(TAG, "Wearable camera permission not granted")
            return null
        }
        if (!ensureStarted()) return null
        if (!ensureCameraStreaming(keepStreaming = isStreaming && videoListener != null)) return null
        val stream = camera?.stream ?: return null
        var jpeg: ByteArray? = null
        stream.capturePhoto()
            .onSuccess { photo -> jpeg = photoToJpeg(photo) }
            .onFailure { error, _ -> Log.e(TAG, "capturePhoto failed: ${error.description}") }
        if (videoListener == null) {
            stopStreamOnly()
        }
        return jpeg
    }

    suspend fun startVideo(onFrame: (String, Int) -> Unit): Boolean {
        if (!WearablesInit.cameraPermissionGranted()) {
            Log.w(TAG, "Wearable camera permission not granted")
            return false
        }
        videoListener = onFrame
        frameIndex = 0
        if (!ensureStarted()) return false
        return ensureCameraStreaming(keepStreaming = true)
    }

    fun stopVideo() {
        videoListener = null
        stopStreamOnly()
    }

    fun stopSession() {
        videoListener = null
        stopStreamOnly()
        session?.stop()
        cleanupSessionRefs()
    }

    private suspend fun ensureStarted(): Boolean {
        warmup()
        if (!WearablesInit.initialized) return false
        val existing = session
        if (existing != null && sessionState.value == DeviceSessionState.STARTED) {
            return true
        }
        if (existing != null && sessionState.value == DeviceSessionState.PAUSED) {
            Log.w(TAG, "Session is PAUSED — not forcing restart")
            return false
        }
        if (existing != null && sessionState.value == DeviceSessionState.STOPPED) {
            cleanupSessionRefs()
        }

        var created: DeviceSession? = null
        Wearables.createSession(AutoDeviceSelector())
            .onSuccess { created = it }
            .onFailure { error, _ -> Log.e(TAG, "createSession failed: ${error.description}") }
        val deviceSession = created ?: return false
        session = deviceSession
        paused = false
        stateJob =
            scope.launch {
                deviceSession.state.collect { state ->
                    sessionState.value = state
                    when (state) {
                        DeviceSessionState.STARTED -> Unit
                        DeviceSessionState.PAUSED -> {
                            paused = true
                            _streaming.value = false
                            Log.w(TAG, "DeviceSession PAUSED — stopping frame expectations")
                        }
                        DeviceSessionState.STOPPED -> cleanupSessionRefs()
                        else -> Unit
                    }
                }
            }
        errorJob =
            scope.launch {
                deviceSession.errors.collect { Log.e(TAG, "session error: ${it.description}") }
            }
        deviceSession.start()
        val started =
            withTimeoutOrNull(15_000) {
                deviceSession.state.first { it == DeviceSessionState.STARTED }
            }
        return started != null && !paused
    }

    private suspend fun ensureCameraStreaming(keepStreaming: Boolean): Boolean {
        if (paused) return false
        val deviceSession = session ?: return false
        if (sessionState.value != DeviceSessionState.STARTED) return false

        if (camera == null) {
            var attached: Camera? = null
            deviceSession
                .addCamera(
                    StreamConfiguration(
                        videoQuality = VideoQuality.LOW,
                        frameRate = 7,
                        compressVideo = false,
                    ),
                )
                .onSuccess { attached = it }
                .onFailure { error, _ -> Log.e(TAG, "addCamera failed: ${error.description}") }
            camera = attached ?: return false
        }

        val stream = camera?.stream ?: return false
        streamStateJob?.cancel()
        streamErrorJob?.cancel()
        frameJob?.cancel()

        streamStateJob =
            scope.launch {
                stream.state.collect { state ->
                    _streaming.value = state == StreamState.STREAMING
                    if (state == StreamState.STOPPED || state == StreamState.CLOSED) {
                        if (!keepStreaming) {
                            detachCamera()
                        }
                    }
                }
            }
        streamErrorJob =
            scope.launch {
                stream.errorStream.collect { Log.e(TAG, "stream error: ${it.description}") }
            }
        frameJob =
            scope.launch(Dispatchers.Default) {
                stream.videoStream.collect { frame ->
                    val listener = videoListener ?: return@collect
                    val jpeg = videoFrameToJpeg(frame) ?: return@collect
                    listener(Base64.encodeToString(jpeg, Base64.NO_WRAP), frameIndex++)
                }
            }

        stream.start().onFailure { error, _ ->
            Log.e(TAG, "stream.start failed: ${error.description}")
        }
        val streaming =
            withTimeoutOrNull(10_000) {
                stream.state.first { it == StreamState.STREAMING || it == StreamState.STARTED }
            }
        return streaming != null
    }

    private fun stopStreamOnly() {
        frameJob?.cancel()
        streamStateJob?.cancel()
        streamErrorJob?.cancel()
        frameJob = null
        streamStateJob = null
        streamErrorJob = null
        _streaming.value = false
        try {
            camera?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "camera.stop: ${e.message}")
        }
        camera = null
    }

    private fun detachCamera() {
        stopStreamOnly()
    }

    private fun cleanupSessionRefs() {
        stopStreamOnly()
        stateJob?.cancel()
        errorJob?.cancel()
        stateJob = null
        errorJob = null
        session = null
        sessionState.value = null
        paused = false
    }

    fun destroy() {
        stopSession()
        scope.cancel()
    }
}

private fun photoToJpeg(photo: PhotoData): ByteArray? {
    return when (photo) {
        is PhotoData.Bitmap -> {
            val out = ByteArrayOutputStream()
            photo.bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            out.toByteArray()
        }
        is PhotoData.HEIC -> {
            val bytes = bufferBytes(photo.data)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bitmap ->
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
                out.toByteArray()
            } ?: bytes
        }
        else -> {
            runCatching {
                val data = photo.javaClass.methods.firstOrNull { it.name == "getData" }?.invoke(photo)
                when (data) {
                    is ByteArray -> data
                    is ByteBuffer -> bufferBytes(data)
                    else -> null
                }
            }.getOrNull()
        }
    }
}

private fun videoFrameToJpeg(frame: VideoFrame): ByteArray? {
    if (frame.isCompressed || frame.isCodecConfig) return null
    val width = frame.width
    val height = frame.height
    if (width <= 0 || height <= 0) return null
    val yuv = bufferBytes(frame.buffer)
    val expected = width * height * 3 / 2
    if (yuv.size < expected) return null
    val nv21 = i420ToNv21(yuv, width, height)
    return try {
        val image = YuvImage(nv21, ImageFormat.NV21, width, height, null)
        val out = ByteArrayOutputStream()
        image.compressToJpeg(Rect(0, 0, width, height), 60, out)
        out.toByteArray()
    } catch (e: Exception) {
        Log.w(TAG, "YUV to JPEG failed: ${e.message}")
        null
    }
}

private fun i420ToNv21(i420: ByteArray, width: Int, height: Int): ByteArray {
    val ySize = width * height
    val nv21 = ByteArray(ySize * 3 / 2)
    System.arraycopy(i420, 0, nv21, 0, ySize)
    val uStart = ySize
    val vStart = ySize + ySize / 4
    var o = ySize
    var i = 0
    val chroma = ySize / 4
    while (i < chroma) {
        nv21[o++] = i420[vStart + i]
        nv21[o++] = i420[uStart + i]
        i++
    }
    return nv21
}

private fun bufferBytes(buffer: ByteBuffer): ByteArray {
    val dup = buffer.duplicate()
    val bytes = ByteArray(dup.remaining())
    dup.get(bytes)
    return bytes
}
