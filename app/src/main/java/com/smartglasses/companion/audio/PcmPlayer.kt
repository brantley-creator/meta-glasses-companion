package com.smartglasses.companion.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Base64
import android.util.Log
import java.io.ByteArrayOutputStream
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
            Log.w(TAG, "No buffered chunks for turn $turnId — text may show with no audio")
            onPlaybackComplete?.invoke()
            return
        }
        val pcm = decodeChunks(chunks)
        if (pcm.isEmpty()) {
            Log.w(TAG, "Turn $turnId had chunks but no decodable PCM")
            onPlaybackComplete?.invoke()
            return
        }
        Log.i(TAG, "Playing turn $turnId pcmBytes=${pcm.size}")
        playPcm(pcm)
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

    private fun decodeChunks(chunks: Array<String?>): ByteArray {
        val out = ByteArrayOutputStream()
        for (encoded in chunks) {
            if (encoded.isNullOrBlank()) continue
            try {
                out.write(Base64.decode(encoded, Base64.NO_WRAP))
            } catch (e: Exception) {
                Log.e(TAG, "Bad PCM chunk", e)
            }
        }
        return out.toByteArray()
    }

    private fun playPcm(pcm: ByteArray) {
        interruptQuiet()
        val minBuf =
            AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        if (minBuf <= 0) {
            Log.e(TAG, "AudioTrack min buffer invalid: $minBuf")
            onPlaybackComplete?.invoke()
            return
        }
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
                .setBufferSizeInBytes(maxOf(minBuf, SAMPLE_RATE * 2 / 5))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        if (created.state != AudioTrack.STATE_INITIALIZED) {
            Log.e(TAG, "Playback AudioTrack not initialized")
            created.release()
            onPlaybackComplete?.invoke()
            return
        }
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
                    // write() finishing is not playback. The old remaining-ms
                    // math treated bytes written as time already heard, then
                    // stop()'d the track in ~60ms — glasses got silence.
                    if (playing) {
                        drainPlayback(created, pcm.size / 2)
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

    private fun drainPlayback(output: AudioTrack, totalFrames: Int) {
        val durationMs = (totalFrames * 1000L / SAMPLE_RATE).coerceAtMost(30_000)
        val deadline = System.currentTimeMillis() + durationMs
        Log.i(TAG, "Draining playback frames=$totalFrames durationMs=$durationMs")
        while (playing && System.currentTimeMillis() < deadline) {
            val head =
                try {
                    output.playbackHeadPosition
                } catch (_: Exception) {
                    -1
                }
            if (head >= totalFrames - 1) break
            Thread.sleep(20)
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
