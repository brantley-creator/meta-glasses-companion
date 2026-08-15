package com.smartglasses.companion.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import android.util.Log
import kotlin.concurrent.thread

private const val TAG = "PcmPlayer"
private const val SAMPLE_RATE = 16_000

private const val LOOPBACK_GAIN = 0.55f

class PcmPlayer {
    private val turnChunks = LinkedHashMap<String, Array<String?>>()
    private var track: AudioTrack? = null
    private var playThread: Thread? = null
    @Volatile private var playing = false
    @Volatile private var cancelled = false
    @Volatile private var streamingLoopback = false
    @Volatile var isPlaying: Boolean = false
        private set

    var onPlaybackComplete: (() -> Unit)? = null

    fun bufferChunk(base64: String, turnId: String, sequence: Int) {
        val chunks = turnChunks.getOrPut(turnId) { arrayOfNulls(maxOf(sequence + 1, 8)) }
        val grown =
            if (sequence >= chunks.size) {
                chunks.copyOf(sequence + 8).also { turnChunks[turnId] = it }
            } else {
                chunks
            }
        grown[sequence] = base64
    }

    fun playTurn(turnId: String) {
        val chunks = turnChunks.remove(turnId) ?: run {
            Log.d(TAG, "No buffered chunks for turn $turnId")
            onPlaybackComplete?.invoke()
            return
        }
        val joined =
            chunks.filterNotNull().joinToString(separator = "")
        if (joined.isBlank()) {
            onPlaybackComplete?.invoke()
            return
        }
        playBase64(joined)
    }

    fun interrupt() {
        stopLoopback()
        cancelled = true
        playing = false
        isPlaying = false
        turnChunks.clear()
        try {
            track?.pause()
            track?.flush()
            track?.stop()
        } catch (_: Exception) {
        }
        playThread?.join(300)
        releaseTrack()
        Log.d(TAG, "Playback interrupted")
    }

    fun startLoopback(): Boolean {
        interruptQuiet()
        val minBuf =
            AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        val created =
            try {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(maxOf(minBuf, SAMPLE_RATE / 10))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (e: Exception) {
                Log.e(TAG, "Loopback AudioTrack failed", e)
                return false
            }
        if (created.state != AudioTrack.STATE_INITIALIZED) {
            Log.e(TAG, "Loopback AudioTrack not initialized")
            created.release()
            return false
        }
        track = created
        streamingLoopback = true
        cancelled = false
        created.play()
        Log.d(TAG, "Loopback playback started")
        return true
    }

    fun writeLoopback(pcm: ByteArray) {
        val output = track
        if (!streamingLoopback || output == null || pcm.isEmpty()) return
        try {
            output.write(attenuate(pcm, LOOPBACK_GAIN), 0, pcm.size)
        } catch (e: Exception) {
            Log.w(TAG, "Loopback write: ${e.message}")
        }
    }

    fun stopLoopback() {
        if (!streamingLoopback) return
        streamingLoopback = false
        try {
            track?.pause()
            track?.flush()
            track?.stop()
        } catch (_: Exception) {
        }
        releaseTrack()
        Log.d(TAG, "Loopback playback stopped")
    }

    private fun playBase64(base64: String) {
        interruptQuiet()
        val pcm =
            try {
                Base64.decode(base64, Base64.NO_WRAP)
            } catch (e: Exception) {
                Log.e(TAG, "Bad PCM payload", e)
                onPlaybackComplete?.invoke()
                return
            }
        val minBuf =
            AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        val created =
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBuf, pcm.size))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        track = created
        cancelled = false
        playing = true
        isPlaying = true
        created.play()
        playThread =
            thread(name = "pcm-play", isDaemon = true) {
                try {
                    var offset = 0
                    while (playing && offset < pcm.size) {
                        val written = created.write(pcm, offset, minOf(4096, pcm.size - offset))
                        if (written <= 0) break
                        offset += written
                    }
                    if (playing) {
                        // Drain remaining playback roughly.
                        val ms = (pcm.size / 2) * 1000 / SAMPLE_RATE
                        val remaining = (ms - (offset / 2 * 1000 / SAMPLE_RATE)).coerceAtLeast(0)
                        Thread.sleep(remaining.toLong().coerceAtMost(30_000))
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Playback error", e)
                } finally {
                    val finished = playing && !cancelled
                    isPlaying = false
                    playing = false
                    releaseTrack()
                    if (finished) onPlaybackComplete?.invoke()
                }
            }
    }

    private fun interruptQuiet() {
        cancelled = true
        playing = false
        try {
            track?.pause()
            track?.flush()
            track?.stop()
        } catch (_: Exception) {
        }
        playThread?.join(2_000)
        releaseTrack()
    }

    private fun releaseTrack() {
        try {
            track?.release()
        } catch (_: Exception) {
        }
        track = null
    }

    private fun attenuate(pcm: ByteArray, gain: Float): ByteArray {
        val out = ByteArray(pcm.size)
        var i = 0
        while (i + 1 < pcm.size) {
            val sample = ((pcm[i].toInt() and 0xff) or (pcm[i + 1].toInt() shl 8)).toShort()
            val scaled = (sample * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = (scaled and 0xff).toByte()
            out[i + 1] = ((scaled shr 8) and 0xff).toByte()
            i += 2
        }
        return out
    }
}
